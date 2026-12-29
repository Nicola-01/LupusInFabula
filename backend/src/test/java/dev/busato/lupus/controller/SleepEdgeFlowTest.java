package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * The SLEEP confirmation of MASTER_FREE (expected-behavior.md section 6): who may sleep, what SLEEP never does
 * (log, insights, the night's order), and the night closing with only the sleepers. Each test runs in a
 * transaction rolled back at the end. The setup and the helpers are the ones of {@link MasterFreeFixesFlowTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SleepEdgeFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  // seven seats: the creator is one of the players
  private static final String[] SEATED = {"sl-boss", "sl-p1", "sl-p2", "sl-p3", "sl-p4", "sl-p5", "sl-p6"};

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    for (String name : SEATED) signup(name);
  }

  private void signup(String username) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/signup")
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"username\": \"%s\", \"email\": \"%s@test.it\", \"password\": \"%s\"}"
                        .formatted(username, username, PASSWORD)))
            .andExpect(status().isCreated())
            .andReturn();
    sessions.put(username, (MockHttpSession) result.getRequest().getSession(false));
  }

  /** A MASTER_FREE game with the given roles (seven cards); the creator makes it. */
  private String create(String roles) throws Exception {
    return create(roles, "");
  }

  /** As create, with extra JSON fields appended to the body (e.g. ", \"timerMinutes\": 5"). */
  private String create(String roles, String extra) throws Exception {
    String body =
        "{\"players\": [\"sl-boss\", \"sl-p1\", \"sl-p2\", \"sl-p3\", \"sl-p4\", \"sl-p5\", \"sl-p6\"], "
            + "\"roles\": {" + roles + "}, \"settings\": [\"MASTER_FREE\"]" + extra + "}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get("sl-boss"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** A game with the roles fixed by seat (bySeat[0] = seat 1): the roles are dealt at random otherwise. */
  private String gameWith(String roles, Role... bySeat) throws Exception {
    String game = create(roles);
    fixRoles(game, bySeat);
    return game;
  }

  /** The common setup: seat 1 wolf, seat 2 seer, seats 3..7 farmers. */
  private String freshGame() throws Exception {
    return gameWith("\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5",
        Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
  }

  /** POST /game/actions/{publicId} as the given user. */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** GET /game/actions/{publicId} as the given user. */
  private ResultActions actionsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/actions/" + publicId).session(sessions.get(user)));
  }

  /** The options of one type offered to the user by GET /game/actions (empty when none). */
  private List<?> optionsOf(String user, String publicId, String type) throws Exception {
    String json = actionsOf(user, publicId).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return JsonPath.read(json, "$.actions[?(@.type == '" + type + "')]");
  }

  /** POST /game/status/{publicId} with a command, as the given user. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** GET /game/insights/{publicId} as the given user. */
  private ResultActions insightsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/insights/" + publicId).session(sessions.get(user)));
  }

  /** Every living seat without a night power confirms SLEEP: the night closes when all have confirmed (MASTER_FREE). */
  private void sleepers(String publicId) throws Exception {
    for (String user : everyone(publicId)) {
      if (optionsOf(user, publicId, "SLEEP").isEmpty()) continue;
      play(user, publicId, actions(act(user, "SLEEP", null))).andExpect(status().isOk());
    }
  }

  /** One night action as JSON; target null = no target. */
  private static String act(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": %s}"
        .formatted(actor, type, target == null ? "null" : "\"" + target + "\"");
  }

  /** A body with the given actions (JSON objects from act). */
  private static String actions(String... items) {
    return "{\"actions\": [" + String.join(", ", items) + "]}";
  }

  /** The username of the seat n (1-based), from the list returned by everyone. */
  private static String at(List<String> table, int seat) {
    return table.get(seat - 1);
  }

  private Game loadGame(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(loadGame(publicId));
  }

  /** Every seat, by username, in seat order: index 0 is seat 1. */
  private List<String> everyone(String publicId) {
    return seats(publicId).stream().sorted(Comparator.comparingInt(GamePlayer::getSeat))
        .map(gp -> gp.getPlayer().getUsername()).toList();
  }

  /** True once the player has died in some step of this game. */
  private boolean isDead(String publicId, String username) {
    return seats(publicId).stream()
        .filter(gp -> gp.getPlayer().getUsername().equals(username))
        .findFirst()
        .orElseThrow()
        .getDeathRound() != null;
  }

  /** Makes the running deadline of the game already passed (the test stands in for the clock). */
  private void expireDeadline(String publicId) {
    loadGame(publicId).setDeadline(Instant.now().minusSeconds(1));
  }

  /** Sets the role of every seat (bySeat[0] = seat 1). */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  // 1 (section 6): the pack cannot sleep, the puppy included; the puppy has no SLEEP option
  @Test
  void puppyAndPackCannotSleep() throws Exception {
    String game = gameWith("\"WOLF\": 1, \"PUPPY\": 1, \"SEER\": 1, \"FARMER\": 4",
        Role.WOLF, Role.PUPPY, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = everyone(game);

    play(at(s, 2), game, actions(act(at(s, 2), "SLEEP", null))).andExpect(status().isBadRequest());
    play(at(s, 1), game, actions(act(at(s, 1), "SLEEP", null))).andExpect(status().isBadRequest());
    assertThat(optionsOf(at(s, 2), game, "SLEEP")).isEmpty();
  }

  // 2 (section 6): a dorky outside the pack points at night, so he has a POINT and no SLEEP
  @Test
  void dorkyCannotSleep() throws Exception {
    String game = gameWith("\"WOLF\": 1, \"DORKY\": 1, \"SEER\": 1, \"FARMER\": 4",
        Role.WOLF, Role.DORKY, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = everyone(game);

    play(at(s, 2), game, actions(act(at(s, 2), "SLEEP", null))).andExpect(status().isBadRequest());
    assertThat(optionsOf(at(s, 2), game, "POINT")).hasSize(1);
    assertThat(optionsOf(at(s, 2), game, "SLEEP")).isEmpty();
  }

  // 3 (section 6): SLEEP with a target, or with other actions in the same request, is 400 and consumes nothing
  @Test
  void sleepWithATargetOrWithOtherActionsIsBadRequest() throws Exception {
    String game = freshGame();
    List<String> s = everyone(game);

    play(at(s, 3), game, actions(act(at(s, 3), "SLEEP", at(s, 4)))).andExpect(status().isBadRequest());
    play(at(s, 3), game, actions(act(at(s, 3), "SLEEP", null), act(at(s, 3), "SLEEP", null)))
        .andExpect(status().isBadRequest());
    play(at(s, 3), game, actions(act(at(s, 3), "SLEEP", null))).andExpect(status().isOk());
  }

  // 4 (section 6): in the day (VOTE) SLEEP is refused and the farmer has no SLEEP option
  @Test
  void sleepByDayIsBadRequest() throws Exception {
    String game = freshGame();
    List<String> s = everyone(game);
    sleepers(game);
    play(at(s, 2), game, actions(act(at(s, 2), "INVESTIGATE", at(s, 1)))).andExpect(status().isOk());
    play(at(s, 1), game, actions(act(at(s, 1), "MAUL", at(s, 7))))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    play(at(s, 3), game, actions(act(at(s, 3), "SLEEP", null))).andExpect(status().isBadRequest());
    assertThat(optionsOf(at(s, 3), game, "SLEEP")).isEmpty();
  }

  // 5 (section 6): SLEEP never reaches the log nor the insights; the night's log is the two powers only
  @Test
  void sleepIsNeverLoggedNorAnswered() throws Exception {
    String game = freshGame();
    List<String> s = everyone(game);
    sleepers(game);
    play(at(s, 2), game, actions(act(at(s, 2), "INVESTIGATE", at(s, 1)))).andExpect(status().isOk());
    play(at(s, 1), game, actions(act(at(s, 1), "MAUL", at(s, 7))))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    List<GameAction> log = gameActionRepository.findLog(loadGame(game));
    assertThat(log).noneMatch(a -> a.getType() == ActionType.SLEEP);
    assertThat(log).extracting(GameAction::getType)
        .containsExactlyInAnyOrder(ActionType.INVESTIGATE, ActionType.MAUL);

    insightsOf(at(s, 3), game)
        .andExpect(jsonPath("$.insights", empty()))
        .andExpect(jsonPath("$.blocked", empty()));
    insightsOf(at(s, 2), game).andExpect(jsonPath("$.insights", hasSize(1)));
  }

  // 6 (section 6): the night closes on the last confirmation whatever the order; only s7 dies
  @Test
  void nightClosingDoesNotDependOnTheOrder() throws Exception {
    // (a) farmers first, then the seer, then the wolf
    String first = freshGame();
    List<String> s = everyone(first);
    for (int seat = 3; seat <= 7; seat++) {
      play(at(s, seat), first, actions(act(at(s, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    play(at(s, 2), first, actions(act(at(s, 2), "INVESTIGATE", at(s, 1))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(at(s, 1), first, actions(act(at(s, 1), "MAUL", at(s, 7))))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(at(s, 7))));
    command("sl-boss", first, "END_GAME").andExpect(status().isOk());

    // (b) the wolf first, then the seer, then the farmers one by one
    String second = freshGame();
    List<String> t = everyone(second);
    play(at(t, 1), second, actions(act(at(t, 1), "MAUL", at(t, 7))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(at(t, 2), second, actions(act(at(t, 2), "INVESTIGATE", at(t, 1))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    for (int seat = 3; seat <= 6; seat++) {
      play(at(t, seat), second, actions(act(at(t, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    play(at(t, 7), second, actions(act(at(t, 7), "SLEEP", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(at(t, 7))));
  }

  // 7 (section 6): the victim is alive until the night is resolved, so he must still sleep
  @Test
  void victimMustStillSleep() throws Exception {
    String game = freshGame();
    List<String> s = everyone(game);
    play(at(s, 1), game, actions(act(at(s, 1), "MAUL", at(s, 7))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(at(s, 2), game, actions(act(at(s, 2), "INVESTIGATE", at(s, 1))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    for (int seat = 3; seat <= 6; seat++) {
      play(at(s, seat), game, actions(act(at(s, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    assertThat(isDead(game, at(s, 7))).isFalse();

    play(at(s, 7), game, actions(act(at(s, 7), "SLEEP", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(at(s, 7))));
    assertThat(isDead(game, at(s, 7))).isTrue();
  }

  // 8 (section 6, rule H): a night without powers closes on the sleeps, the lone puppy included (rule 46: he cannot attack)
  @Test
  void nightWithoutPowersCloses() throws Exception {
    String game = gameWith("\"PUPPY\": 1, \"FARMER\": 6",
        Role.PUPPY, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = everyone(game);

    for (int seat = 2; seat <= 7; seat++) {
      play(at(s, seat), game, actions(act(at(s, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    play(at(s, 1), game, actions(act(at(s, 1), "SLEEP", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", empty()));
  }

  // 9 (section 6, rule H): the lone puppy on night 1 is offered SLEEP, and no attack
  @Test
  void lonePuppyOnNightOneGetsTheSleepOption() throws Exception {
    String game = gameWith("\"PUPPY\": 1, \"FARMER\": 6",
        Role.PUPPY, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = everyone(game);

    assertThat(optionsOf(at(s, 1), game, "SLEEP")).hasSize(1);
    assertThat(optionsOf(at(s, 1), game, "MAUL")).isEmpty();
    play(at(s, 1), game, actions(act(at(s, 1), "MAUL", at(s, 2)))).andExpect(status().isBadRequest());
  }

  // 10 (section 6, rule H): the puppy on night 2 can attack: he gets MAUL, and SLEEP is refused
  @Test
  void puppyOnNightTwoMaulsAndCannotSleep() throws Exception {
    String game = gameWith("\"PUPPY\": 1, \"FARMER\": 6",
        Role.PUPPY, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = everyone(game);
    for (int seat = 2; seat <= 7; seat++) {
      play(at(s, seat), game, actions(act(at(s, seat), "SLEEP", null))).andExpect(status().isOk());
    }
    play(at(s, 1), game, actions(act(at(s, 1), "SLEEP", null))).andExpect(status().isOk());

    // the day: seats 1..6 vote seat 7, seat 7 votes seat 6: ballot 1 between 6 and 7, seats 1..5 vote seat 7 out
    for (int seat = 1; seat <= 6; seat++) {
      play(at(s, seat), game, vote(at(s, seat), at(s, 7))).andExpect(status().isOk());
    }
    play(at(s, 7), game, vote(at(s, 7), at(s, 6))).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    for (int seat = 1; seat <= 4; seat++) {
      play(at(s, seat), game, vote(at(s, seat), at(s, 7))).andExpect(status().isOk());
    }
    play(at(s, 5), game, vote(at(s, 5), at(s, 7))).andExpect(jsonPath("$.subphase").value("NIGHT"));

    play(at(s, 1), game, actions(act(at(s, 1), "SLEEP", null))).andExpect(status().isBadRequest());
    assertThat(optionsOf(at(s, 1), game, "SLEEP")).isEmpty();
    assertThat(optionsOf(at(s, 1), game, "MAUL")).hasSize(1);
  }

  /** Setup P: seat 1 wolf, seat 2 puppy, seat 3 seer, seats 4..7 farmers; the timer is optional (extra JSON). */
  private String puppyGame(String extra) throws Exception {
    String game = create("\"WOLF\": 1, \"PUPPY\": 1, \"SEER\": 1, \"FARMER\": 4", extra);
    fixRoles(game, Role.WOLF, Role.PUPPY, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    return game;
  }

  /**
   * Setup P up to the start of round 2: night 1 (the wolf and the puppy maul seat 7, the seer looks at the wolf),
   * day 1 (the wolf is burnt in ballot 1 against seat 4). Round 2 is the puppy's first night alone.
   */
  private void nightOneAndDayOne(String game, List<String> s) throws Exception {
    sleepers(game);
    play(at(s, 3), game, actions(act(at(s, 3), "INVESTIGATE", at(s, 1)))).andExpect(status().isOk());
    // the wolf is the attacker: the puppy cannot confirm his attack, and the wolf alone resolves the night
    play(at(s, 2), game, actions(act(at(s, 1), "MAUL", at(s, 7)))).andExpect(status().isBadRequest());
    play(at(s, 1), game, actions(act(at(s, 1), "MAUL", at(s, 7))))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1: seats 2..7 (seat 7 is dead) vote seat 1, seat 1 votes seat 4 -> ballot 1 between 1 and 4
    for (int seat = 2; seat <= 7; seat++) {
      play(at(s, seat), game, vote(at(s, seat), at(s, 1))).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(at(s, 1), game, vote(at(s, 1), at(s, 4))).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    // ballot 1: the alive non-candidates (2, 3, 5, 6) vote seat 1 -> burnt, round 2 NIGHT in the same answer
    for (int seat : List.of(2, 3, 5)) {
      play(at(s, seat), game, vote(at(s, seat), at(s, 1))).andExpect(status().isOk());
    }
    play(at(s, 6), game, vote(at(s, 6), at(s, 1)))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.eliminated").value(at(s, 1)));
  }

  // 11 (section 6, rule 18): the lone puppy's first night: SLEEP is offered and accepted, no MAUL; then day 2 and round 3
  @Test
  void puppyLeftAloneMidGameSleepsThenMauls() throws Exception {
    String game = puppyGame("");
    List<String> s = everyone(game);
    nightOneAndDayOne(game, s);

    // round 2: the puppy is the last wolf on his first night alone: SLEEP only, a MAUL is refused
    assertThat(optionsOf(at(s, 2), game, "SLEEP")).hasSize(1);
    assertThat(optionsOf(at(s, 2), game, "MAUL")).isEmpty();
    play(at(s, 2), game, actions(act(at(s, 2), "MAUL", at(s, 4)))).andExpect(status().isBadRequest());

    // the seer and the farmers confirm, the night waits for the puppy
    play(at(s, 3), game, actions(act(at(s, 3), "INVESTIGATE", at(s, 2))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    for (int seat = 4; seat <= 6; seat++) {
      play(at(s, seat), game, actions(act(at(s, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    play(at(s, 2), game, actions(act(at(s, 2), "SLEEP", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", empty()));

    // day 2: every seat votes seat 4, except seat 4 who votes seat 5 -> ballot 1 between 4 and 5
    for (int seat : List.of(1, 2, 3, 5, 6, 7)) {
      play(at(s, seat), game, vote(at(s, seat), at(s, 4))).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(at(s, 4), game, vote(at(s, 4), at(s, 5)))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(at(s, 4), at(s, 5))));
    // ballot 1: the alive non-candidates (2, 3, 6) vote seat 4 -> burnt, round 3 NIGHT
    for (int seat : List.of(2, 3)) {
      play(at(s, seat), game, vote(at(s, seat), at(s, 4))).andExpect(status().isOk());
    }
    play(at(s, 6), game, vote(at(s, 6), at(s, 4)))
        .andExpect(jsonPath("$.round").value(3))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    // round 3 is not his first night alone (rule 18): the puppy can attack, so MAUL is offered and SLEEP refused
    play(at(s, 2), game, actions(act(at(s, 2), "SLEEP", null))).andExpect(status().isBadRequest());
    assertThat(optionsOf(at(s, 2), game, "MAUL")).hasSize(1);
    play(at(s, 3), game, actions(act(at(s, 3), "INVESTIGATE", at(s, 2))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(at(s, 5), game, actions(act(at(s, 5), "SLEEP", null))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(at(s, 6), game, actions(act(at(s, 6), "SLEEP", null))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(at(s, 2), game, actions(act(at(s, 2), "MAUL", at(s, 5))))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(at(s, 5))));
    assertThat(isDead(game, at(s, 5))).isTrue();
  }

  // 12 (section 6, rule H): the timer ends the night with the puppy asleep and missing: the night closes, nobody dies
  @Test
  void timeoutWithTheLonePuppyAsleepMissing() throws Exception {
    String game = puppyGame(", \"timerMinutes\": 5");
    List<String> s = everyone(game);
    nightOneAndDayOne(game, s);

    // round 2: the seer and the farmers confirm, the puppy does not: the night is still open
    play(at(s, 3), game, actions(act(at(s, 3), "INVESTIGATE", at(s, 2))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    for (int seat = 4; seat <= 6; seat++) {
      play(at(s, seat), game, actions(act(at(s, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }

    // the timer runs out: the night resolves with what was sent; the missing puppy does nothing
    expireDeadline(game);
    command("sl-boss", game, "TIMEOUT").andExpect(status().isOk());
    // the status command answers no state: the day is read from GET /game/status
    mockMvc.perform(get("/game/status/" + game).session(sessions.get("sl-boss")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, at(s, 2))).isFalse();
    assertThat(seats(game)).allMatch(gp -> gp.getDeathRound() == null || gp.getDeathRound() < 2);
  }

  // 13 (section 6, rule H): the puppy's SLEEP leaves no trace in the log: round 2 has only the seer's INVESTIGATE
  @Test
  void sleepingPuppyIsNotLogged() throws Exception {
    String game = puppyGame("");
    List<String> s = everyone(game);
    nightOneAndDayOne(game, s);

    play(at(s, 3), game, actions(act(at(s, 3), "INVESTIGATE", at(s, 2))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    for (int seat = 4; seat <= 6; seat++) {
      play(at(s, seat), game, actions(act(at(s, seat), "SLEEP", null)))
          .andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    play(at(s, 2), game, actions(act(at(s, 2), "SLEEP", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    List<GameAction> round2 = gameActionRepository.findLog(loadGame(game)).stream()
        .filter(a -> a.getRound() == 2).toList();
    assertThat(round2).extracting(GameAction::getType).containsExactly(ActionType.INVESTIGATE);
  }

  /** One vote as JSON. */
  private static String vote(String voter, String target) {
    return "{\"votes\": [{\"voter\": \"%s\", \"target\": \"%s\"}]}".formatted(voter, target);
  }
}
