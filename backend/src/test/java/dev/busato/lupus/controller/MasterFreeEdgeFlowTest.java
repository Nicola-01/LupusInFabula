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
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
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
import java.util.stream.IntStream;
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
 * MASTER_FREE edge cases over HTTP (rules.md 12, B-D and C): the pack's agreement, the dead at night and at the
 * vote, the timer (TIMEOUT), the plague majority and the rewind. Each test runs in a transaction rolled back at
 * the end. The setup and the helpers are the ones of {@link MasterFreeFlowTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MasterFreeEdgeFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  // seven seats: the creator is one of the players
  private static final String[] SEATED = {"mf-boss", "mf-p1", "mf-p2", "mf-p3", "mf-p4", "mf-p5", "mf-p6"};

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

  /** A MASTER_FREE game with the given roles (seven cards); the creator makes it, optional timer in minutes. */
  private String create(String roles, Integer timerMinutes) throws Exception {
    String timer = timerMinutes == null ? "" : ", \"timerMinutes\": " + timerMinutes;
    String body =
        "{\"players\": [\"mf-boss\", \"mf-p1\", \"mf-p2\", \"mf-p3\", \"mf-p4\", \"mf-p5\", \"mf-p6\"], "
            + "\"roles\": {" + roles + "}, \"settings\": [\"MASTER_FREE\"]" + timer + "}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get("mf-boss"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  private String create(String roles) throws Exception {
    return create(roles, null);
  }

  private static final String WOLF_SEER_FARMERS = "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5";
  private static final String PLAGUE_WOLF_FARMERS = "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 5";

  /** POST /game/actions/{publicId} as the given user. */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private ResultActions actionsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/actions/" + publicId).session(sessions.get(user)));
  }

  /** POST /game/status/{publicId} with a command, as the given user. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** Every living seat without a night power confirms SLEEP: the night closes when all have confirmed (MASTER_FREE). */
  private void sleepers(String publicId) throws Exception {
    for (String user : everyone(publicId)) {
      String json = actionsOf(user, publicId).andReturn().getResponse().getContentAsString();
      if (((List<?>) JsonPath.read(json, "$.actions[?(@.type == 'SLEEP')]")).isEmpty()) continue;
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

  /** A body with one vote. */
  private static String vote(String voter, String target) {
    return "{\"votes\": [{\"voter\": \"%s\", \"target\": \"%s\"}]}".formatted(voter, target);
  }

  private Game loadGame(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(loadGame(publicId));
  }

  private String userWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .findFirst()
        .orElseThrow()
        .getPlayer()
        .getUsername();
  }

  private List<String> usersWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  /** Every seat, by username, in seat order. */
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

  /** The nearest alive player on one side of a seat (the table is round, the dead are skipped). step -1 = left, 1 = right. */
  private String nearestAlive(String publicId, String username, int step) {
    List<GamePlayer> ring = seats(publicId).stream().sorted(Comparator.comparingInt(GamePlayer::getSeat)).toList();
    int n = ring.size();
    int i =
        IntStream.range(0, n)
            .filter(k -> ring.get(k).getPlayer().getUsername().equals(username))
            .findFirst()
            .orElseThrow();
    for (int k = 1; k < n; k++) {
      GamePlayer gp = ring.get(((i + step * k) % n + n) % n);
      if (gp.getDeathRound() == null) return gp.getPlayer().getUsername();
    }
    return null;
  }

  /** Makes the running deadline of the game already passed (the test stands in for the clock). */
  private void expireDeadline(String publicId) {
    loadGame(publicId).setDeadline(Instant.now().minusSeconds(1));
  }

  /** Sets the role of every seat (bySeat[0] = seat 1): the roles are dealt at random, so the test fixes them. */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  /** WOLF_SEER_FARMERS, night 1: the seer looks at the wolf, the wolf mauls the victim; the day starts at the vote. */
  private void nightOne(String game, String seer, String wolf, String victim) throws Exception {
    sleepers(game);
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", victim)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(victim)));
  }

  /**
   * The vote of WOLF_SEER_FARMERS without the dead first farmer: everybody votes the wolf, the wolf votes the
   * second farmer. The subphase stays VOTE until the dead farmer votes too.
   */
  private void votesButTheDeadFarmer(String game, String seer, String wolf, List<String> farmers) throws Exception {
    play(seer, game, vote(seer, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    for (String farmer : farmers.subList(1, 5)) {
      play(farmer, game, vote(farmer, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(wolf, game, vote(wolf, farmers.get(1))).andExpect(jsonPath("$.subphase").value("VOTE"));
  }

  /** The same vote, closed by the dead first farmer: the ballot 1 has the wolf and the second farmer. */
  private void dayToBallot1(String game, String seer, String wolf, List<String> farmers) throws Exception {
    votesButTheDeadFarmer(game, seer, wolf, farmers);
    play(farmers.get(0), game, vote(farmers.get(0), wolf))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, farmers.get(1))));
  }

  /** PLAGUE_WOLF_FARMERS, night 1: the wolf mauls the first farmer, the spreader anoints the second. */
  private void plagueNight(String game, String spreader, String wolf, List<String> farmers) throws Exception {
    sleepers(game);
    play(wolf, game, actions(act(wolf, "MAUL", farmers.get(0)))).andExpect(status().isOk());
    play(spreader, game, actions(act(spreader, "PLAGUE", farmers.get(1))))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
  }

  /** A plague report from one alive player on one anointed. */
  private ResultActions report(String reporter, String game, String anointed) throws Exception {
    return play(reporter, game, actions(act(reporter, "PLAGUE", anointed)));
  }

  // 1 (rules.md MASTER_FREE B: the attacker decides when an explore or a rage is possible)
  @Test
  void berserkerAloneRagesAndTheNightResolves() throws Exception {
    String game = create("\"WOLF\": 1, \"BERSERKER\": 1, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String berserker = userWithRole(game, Role.BERSERKER);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", f1))).andExpect(status().isOk());
    // the berserker is the attacker: his rage (two targets) resolves the night, the wolf needs no confirmation
    play(berserker, game, actions(act(berserker, "RAGE", f1), act(berserker, "RAGE", f2)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, f1)).isTrue();
    assertThat(isDead(game, f2)).isTrue();
    assertThat(isDead(game, berserker)).isTrue();
  }

  // 1b: while the wolf's maul stands (the seer has not confirmed yet), the berserker cannot confirm another attack
  @Test
  void anotherWolfCannotConfirmWhileTheAttackerStands() throws Exception {
    String game = create("\"WOLF\": 1, \"BERSERKER\": 1, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String berserker = userWithRole(game, Role.BERSERKER);
    List<String> farmers = usersWithRole(game, Role.FARMER);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmers.get(0)))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(berserker, game, actions(act(berserker, "RAGE", farmers.get(1)), act(berserker, "RAGE", farmers.get(2))))
        .andExpect(status().isConflict());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmers.get(0))));
    assertThat(isDead(game, farmers.get(1))).isFalse();
  }

  // 2: the explorer alone explores; the wolf cannot confirm his action (the attacker decides, rules.md MASTER_FREE B)
  @Test
  void explorerAloneExploresAndTheNightResolves() throws Exception {
    String game = create("\"WOLF\": 1, \"EXPLORER\": 1, \"KNIGHT\": 1, \"FARMER\": 4");
    String wolf = userWithRole(game, Role.WOLF);
    String explorer = userWithRole(game, Role.EXPLORER);
    String knight = userWithRole(game, Role.KNIGHT);
    String f1 = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(knight, game, actions(act(knight, "PROTECT", f1))).andExpect(status().isOk());
    play(wolf, game, actions(act(explorer, "EXPLORE", f1))).andExpect(status().isBadRequest());
    // the explorer explores: the knight protects the same farmer, the explorer passes him and the night resolves
    play(explorer, game, actions(act(explorer, "EXPLORE", f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(f1)));
  }

  // 2b: the explorer alone mauls: the pending row keeps him as actor
  @Test
  void explorerAloneMaulsAndHisRowKeepsHimAsActor() throws Exception {
    String game = create("\"WOLF\": 1, \"EXPLORER\": 1, \"KNIGHT\": 1, \"FARMER\": 4");
    String wolf = userWithRole(game, Role.WOLF);
    String explorer = userWithRole(game, Role.EXPLORER);
    String knight = userWithRole(game, Role.KNIGHT);
    String f1 = usersWithRole(game, Role.FARMER).get(0);
    String f2 = usersWithRole(game, Role.FARMER).get(1);

    sleepers(game);

    play(explorer, game, actions(act(explorer, "MAUL", f1))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    actionsOf(wolf, game)
        .andExpect(jsonPath("$.pending", hasSize(1)))
        .andExpect(jsonPath("$.pending[0].sender").value(explorer))
        .andExpect(jsonPath("$.pending[0].actor").value(explorer))
        .andExpect(jsonPath("$.pending[0].target").value(f1));
    play(knight, game, actions(act(knight, "PROTECT", f2)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(f1)));
  }

  @Test
  void puppyMustConfirmButCannotAttack() throws Exception {
    // a kamikaze in the deck: the attacker counts, so the puppy's own maul is refused
    String game = create("\"WOLF\": 1, \"PUPPY\": 1, \"SEER\": 1, \"KAMIKAZE\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String puppy = userWithRole(game, Role.PUPPY);
    String seer = userWithRole(game, Role.SEER);
    String f1 = usersWithRole(game, Role.FARMER).get(0);

    // with a living wolf the puppy cannot attack
    sleepers(game);
    play(puppy, game, actions(act(puppy, "MAUL", f1))).andExpect(status().isBadRequest());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    // the puppy is in the pack but cannot attack: his confirmation, for the wolf's maul or his own, is refused
    play(puppy, game, actions(act(wolf, "MAUL", f1))).andExpect(status().isBadRequest());
    play(puppy, game, actions(act(puppy, "MAUL", f1))).andExpect(status().isBadRequest());
    // the wolf alone is enough: the night resolves without the puppy
    play(wolf, game, actions(act(wolf, "MAUL", f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(f1)));
  }

  // 4 (rule 46)
  @Test
  void lonePuppyOnTheFirstNightDoesNotAttack() throws Exception {
    String game = create("\"PUPPY\": 1, \"SEER\": 1, \"FARMER\": 5");
    String puppy = userWithRole(game, Role.PUPPY);
    String seer = userWithRole(game, Role.SEER);
    String f1 = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(puppy, game, actions(act(puppy, "MAUL", f1))).andExpect(status().isBadRequest());
    // the pack cannot attack, so the seer's confirmation alone closes the night
    play(seer, game, actions(act(seer, "INVESTIGATE", puppy)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", empty()));
  }

  // 5
  @Test
  void deadPlayerCannotConfirmAtNightButVotesAtVote() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);
    nightOne(game, seer, wolf, dead);

    // the dead farmer has no night to play at the vote
    play(dead, game, actions(act(dead, "INVESTIGATE", wolf))).andExpect(status().is4xxClientError());
    // everybody else votes: the dead farmer's vote is still missing
    votesButTheDeadFarmer(game, seer, wolf, farmers);
    // the dead farmer votes too: the vote closes into the ballot
    play(dead, game, vote(dead, wolf))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, farmers.get(1))));
  }

  // 6
  @Test
  void deadPlayerCannotVoteInABallot() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    nightOne(game, seer, wolf, farmers.get(0));
    dayToBallot1(game, seer, wolf, farmers);

    // in the ballot the voters are the alive non-candidates: the dead farmer is not one of them
    play(farmers.get(0), game, vote(farmers.get(0), wolf)).andExpect(status().is4xxClientError());
  }

  // 7a (rule C): one alive non-candidate; his timed-out vote sends one of the two candidates to the stake
  @Test
  void timeoutInBallot1() throws Exception {
    // seven seats, four dead before the vote: F1 and F2 and the berserker (rage), the sheriff (shot at a farmer)
    String game = create("\"WOLF\": 1, \"BERSERKER\": 1, \"SHERIFF\": 1, \"SEER\": 1, \"FARMER\": 3", 5);
    fixRoles(game, Role.WOLF, Role.BERSERKER, Role.SHERIFF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String wolf = table.get(0);
    String berserker = table.get(1);
    String sheriff = table.get(2);
    String seer = table.get(3);
    String f1 = table.get(4);
    String f2 = table.get(5);
    String f3 = table.get(6);

    // night 1: the seer looks at F1, the sheriff shoots F3 (a villager: the sheriff dies), the pack rages on F1 and F2
    sleepers(game);
    play(seer, game, actions(act(seer, "INVESTIGATE", f1))).andExpect(status().isOk());
    play(sheriff, game, actions(act(sheriff, "SHOT", f3))).andExpect(status().isOk());
    // the berserker is the attacker: his rage resolves the night (the wolf does not confirm)
    play(berserker, game, actions(act(berserker, "RAGE", f1), act(berserker, "RAGE", f2)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // the vote: the wolf gets five votes, the seer two (from the wolf and F3): ballot 1 has the wolf and the seer
    play(wolf, game, vote(wolf, seer)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(seer, game, vote(seer, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(f3, game, vote(f3, seer)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(f1, game, vote(f1, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(f2, game, vote(f2, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(berserker, game, vote(berserker, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(sheriff, game, vote(sheriff, wolf))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, seer)));

    // ballot 1: nobody votes, F3 is the only alive non-candidate; the timer makes his random vote for a candidate
    expireDeadline(game);
    command("mf-p1", game, "TIMEOUT").andExpect(status().isOk());
    assertThat(gameActionRepository.findLog(loadGame(game)))
        .filteredOn(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.BALLOT_1)
        .hasSize(1)
        .allSatisfy(a -> {
          assertThat(a.getActor().getPlayer().getUsername()).isEqualTo(f3);
          assertThat(List.of(wolf, seer)).contains(a.getTarget().getPlayer().getUsername());
        });
    // one candidate went to the stake, the other lives (the vote is one-sided: no tie)
    assertThat(isDead(game, wolf) != isDead(game, seer)).isTrue();
    assertThat(isDead(game, f3)).isFalse();
  }

  // 7b (rule C): a tie in ballot 1 goes to ballot 2, where the timer sends the random votes
  @Test
  void timeoutInBallot2() throws Exception {
    // the night of packAgreesOnTheBerserkersRage: F1, F2 and the berserker die; alive: wolf, seer, F3, F4
    String game = create("\"WOLF\": 1, \"BERSERKER\": 1, \"SEER\": 1, \"FARMER\": 4", 5);
    fixRoles(game, Role.WOLF, Role.BERSERKER, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String wolf = table.get(0);
    String berserker = table.get(1);
    String seer = table.get(2);
    String f1 = table.get(3);
    String f2 = table.get(4);
    String f3 = table.get(5);
    String f4 = table.get(6);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", f1))).andExpect(status().isOk());
    // the berserker is the attacker: his rage resolves the night (the wolf does not confirm)
    play(berserker, game, actions(act(berserker, "RAGE", f1), act(berserker, "RAGE", f2)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // the vote: the wolf gets five votes, the seer two: ballot 1 has the wolf and the seer
    play(f1, game, vote(f1, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(f2, game, vote(f2, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(berserker, game, vote(berserker, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(wolf, game, vote(wolf, seer)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(seer, game, vote(seer, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(f3, game, vote(f3, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(f4, game, vote(f4, seer))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, seer)));

    // ballot 1: F3 votes the wolf, F4 votes the seer: a tie, both go to ballot 2
    play(f3, game, vote(f3, wolf)).andExpect(status().isOk());
    play(f4, game, vote(f4, seer))
        .andExpect(jsonPath("$.subphase").value("BALLOT_2"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, seer)));

    // ballot 2: nobody votes, the timer runs out; the random votes of F3 and F4 are for the wolf or the seer,
    // and whichever candidate gets the most (a random pick on a tie) goes to the stake
    expireDeadline(game);
    command("mf-p1", game, "TIMEOUT").andExpect(status().isOk());
    assertThat(isDead(game, wolf) != isDead(game, seer)).isTrue();
    assertThat(gameActionRepository.findLog(loadGame(game)))
        .filteredOn(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.BALLOT_2)
        .hasSize(2)
        .allSatisfy(a -> {
          assertThat(List.of(f3, f4)).contains(a.getActor().getPlayer().getUsername());
          assertThat(List.of(wolf, seer)).contains(a.getTarget().getPlayer().getUsername());
        });
  }

  // 8
  @Test
  void twoTimeoutsInARow() throws Exception {
    String game = create(WOLF_SEER_FARMERS, 5);

    // nobody confirms the night: no agreement, no attack
    expireDeadline(game);
    // the status answer has no step result: the subphase and the deaths are read from the game
    command("mf-p1", game, "TIMEOUT").andExpect(status().isOk());
    assertThat(loadGame(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);
    assertThat(seats(game)).allMatch(gp -> gp.getDeathRound() == null);
    // the vote has a new deadline in the future
    command("mf-p1", game, "TIMEOUT").andExpect(status().isBadRequest());

    expireDeadline(game);
    command("mf-p1", game, "TIMEOUT").andExpect(status().isOk());
    assertThat(loadGame(game).getSubphase()).isNotEqualTo(GameSubPhase.VOTE);
    assertThat(gameActionRepository.findLog(loadGame(game)))
        .filteredOn(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.VOTE)
        .hasSize(7)
        .allSatisfy(a -> {
          assertThat(a.getTarget()).isNotNull();
          assertThat(a.getTarget().getSeat()).isNotEqualTo(a.getActor().getSeat());
          assertThat(a.getTarget().getDeathSubphase()).isNotEqualTo(GameSubPhase.NIGHT);
        });
  }

  // 9
  @Test
  void timeoutWithoutTimerIsBadRequestInEverySubphase() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);

    command("mf-p1", game, "TIMEOUT").andExpect(status().isBadRequest());
    nightOne(game, seer, wolf, farmers.get(0));
    command("mf-p1", game, "TIMEOUT").andExpect(status().isBadRequest());
  }

  // 10 (rule D: the majority counts only the living)
  @Test
  void plagueMajorityCountsOnlyAlivePlayers() throws Exception {
    String game = create(PLAGUE_WOLF_FARMERS);
    // seat 1 the spreader, seat 2 the wolf, seats 3..7 farmers: the anointed is seat 5, its neighbours seats 4 and 6
    fixRoles(game, Role.PLAGUE_SPREADER, Role.WOLF, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String spreader = table.get(0);
    String wolf = table.get(1);
    String f1 = table.get(2);
    String left = table.get(3);
    String f2 = table.get(4);
    String right = table.get(5);
    String seat7 = table.get(6);
    plagueNight(game, spreader, wolf, List.of(f1, f2, left, right, seat7));

    // F1 (seat 3) died at night: his report does not count
    report(f1, game, f2).andExpect(status().is4xxClientError());
    // six alive: a majority is four reports, three are not enough
    report(spreader, game, f2).andExpect(jsonPath("$.subphase").value("VOTE"));
    report(left, game, f2).andExpect(jsonPath("$.subphase").value("VOTE"));
    report(right, game, f2).andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, f2)).isFalse();

    report(seat7, game, f2)
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(f2)));
    assertThat(isDead(game, f2)).isTrue();
    // the same reporter again, on a player already dead: no longer anointed
    report(spreader, game, f2).andExpect(status().is4xxClientError());
  }

  // 11 (rule D: the chain)
  @Test
  void plagueChainInMasterFree() throws Exception {
    String game = create(PLAGUE_WOLF_FARMERS);
    // seat 1 the spreader, seat 2 the wolf, seats 3..7 farmers: the anointed is seat 5, its neighbours seats 4 and 6
    fixRoles(game, Role.PLAGUE_SPREADER, Role.WOLF, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String spreader = table.get(0);
    String wolf = table.get(1);
    String f1 = table.get(2);
    String seat4 = table.get(3);
    String f2 = table.get(4);
    String seat6 = table.get(5);
    String seat7 = table.get(6);
    plagueNight(game, spreader, wolf, List.of(f1, f2, seat4, seat6, seat7));
    // six alive: four reports (the spreader and three farmers) kill F2
    report(spreader, game, f2).andExpect(status().isOk());
    report(seat4, game, f2).andExpect(status().isOk());
    report(seat6, game, f2).andExpect(status().isOk());
    report(seat7, game, f2).andExpect(jsonPath("$.deaths", contains(f2)));

    // five alive: the anointed are the nearest alive seats on each side of F2 (seats 4 and 6)
    assertThat(nearestAlive(game, f2, -1)).isEqualTo(seat4);
    assertThat(nearestAlive(game, f2, 1)).isEqualTo(seat6);
    // seat 7 is alive but not anointed: rejected
    report(spreader, game, seat7).andExpect(status().is4xxClientError());

    // the left neighbour: more than half of five is three reports, from alive players other than him
    report(spreader, game, seat4)
        .andExpect(jsonPath("$.deaths", empty()));
    report(wolf, game, seat4)
        .andExpect(jsonPath("$.deaths", empty()));
    assertThat(isDead(game, seat4)).isFalse();
    report(seat7, game, seat4).andExpect(jsonPath("$.deaths", contains(seat4)));
    assertThat(isDead(game, seat4)).isTrue();
  }

  /** Four reports on f2 from seats 1, 4, 6 and 7 (the fourth kills him): the answer of the fourth. */
  private ResultActions fourReportsOn(String game, String s1, String s4, String s6, String s7, String f2) throws Exception {
    report(s1, game, f2).andExpect(status().isOk());
    report(s4, game, f2).andExpect(status().isOk());
    report(s6, game, f2).andExpect(status().isOk());
    return report(s7, game, f2);
  }

  // 11b (rule D in a vote: a vote for the plague victim is cast again)
  @Test
  void voteForAPlagueVictimIsCastAgain() throws Exception {
    String game = create(PLAGUE_WOLF_FARMERS);
    fixRoles(game, Role.PLAGUE_SPREADER, Role.WOLF, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String s1 = table.get(0);
    String wolf = table.get(1);
    String f1 = table.get(2);
    String s4 = table.get(3);
    String f2 = table.get(4);
    String s6 = table.get(5);
    String s7 = table.get(6);
    plagueNight(game, s1, wolf, List.of(f1, f2, s4, s6, s7));
    play(wolf, game, vote(wolf, f2)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(s7, game, vote(s7, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    // f2 dies in the vote: the wolf's vote for him goes, the vote of s7 stays
    fourReportsOn(game, s1, s4, s6, s7, f2)
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(f2)));
    play(s7, game, vote(s7, wolf)).andExpect(status().isConflict());
    for (String voter : List.of(s1, f1, f2, s4, s6)) {
      play(voter, game, vote(voter, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(wolf, game, vote(wolf, s4))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, s4)));
  }

  // 11c (rule D in a ballot: the vote for the plague victim is cast again)
  @Test
  void ballotVoteForAPlagueVictimIsCastAgain() throws Exception {
    String game = create(PLAGUE_WOLF_FARMERS);
    fixRoles(game, Role.PLAGUE_SPREADER, Role.WOLF, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String s1 = table.get(0);
    String wolf = table.get(1);
    String f1 = table.get(2);
    String s4 = table.get(3);
    String f2 = table.get(4);
    String s6 = table.get(5);
    String s7 = table.get(6);
    plagueNight(game, s1, wolf, List.of(f1, f2, s4, s6, s7));
    for (String voter : List.of(s1, f1, f2, s4, s6)) {
      play(voter, game, vote(voter, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(s7, game, vote(s7, s4)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(wolf, game, vote(wolf, f2))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f2, s4)));
    // the ballot voters are the alive non-candidates: the spreader, s6 and s7
    play(s1, game, vote(s1, f2)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    // f2 dies in the ballot: his candidacy goes, the vote of the spreader for him goes too
    fourReportsOn(game, s1, s4, s6, s7, f2)
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, s4)));
    play(s1, game, vote(s1, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    play(s6, game, vote(s6, wolf)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    play(s7, game, vote(s7, s4)).andExpect(jsonPath("$.winner").value("FARMERS"));
  }

  // 11d (rule D: the last missing voter of a ballot dies of the plague: the ballot is counted now)
  @Test
  void ballotCountsWhenThePlagueKillsTheLastMissingVoter() throws Exception {
    String game = create(PLAGUE_WOLF_FARMERS);
    fixRoles(game, Role.PLAGUE_SPREADER, Role.WOLF, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String s1 = table.get(0);
    String wolf = table.get(1);
    String f1 = table.get(2);
    String s4 = table.get(3);
    String f2 = table.get(4);
    String s6 = table.get(5);
    String s7 = table.get(6);
    plagueNight(game, s1, wolf, List.of(f1, f2, s4, s6, s7));
    for (String voter : List.of(s1, f1, f2, s4, s6, s7)) {
      play(voter, game, vote(voter, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(wolf, game, vote(wolf, s4))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, s4)));
    // f2 is the only ballot voter still missing
    for (String voter : List.of(s1, s6, s7)) {
      play(voter, game, vote(voter, wolf)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    }
    fourReportsOn(game, s1, s4, s6, s7, f2)
        .andExpect(jsonPath("$.winner").value("FARMERS"))
        .andExpect(jsonPath("$.deaths", contains(f2, wolf)));
    assertThat(isDead(game, f2)).isTrue();
    assertThat(isDead(game, wolf)).isTrue();
  }

  // 12 (rewind)
  @Test
  void rewindClearsPackPendingConfirmations() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String w1 = wolves.get(0);
    String w2 = wolves.get(1);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", w1))).andExpect(status().isOk());
    play(w1, game, actions(act(w1, "MAUL", f1))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(w2, game, actions(act(w1, "MAUL", f1))).andExpect(jsonPath("$.subphase").value("VOTE"));
    // the day: one vote is pending
    play(w1, game, vote(w1, f2)).andExpect(status().isOk());
    actionsOf(w1, game).andExpect(jsonPath("$.pending", hasSize(1)));

    command("mf-boss", game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());
    assertThat(loadGame(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
    assertThat(isDead(game, f1)).isFalse();
    actionsOf(w1, game).andExpect(jsonPath("$.pending", empty()));

    // the wolves start the night again: the new attack is the only pending one
    play(w1, game, actions(act(w1, "MAUL", f2))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    actionsOf(w2, game)
        .andExpect(jsonPath("$.pending", hasSize(1)))
        .andExpect(jsonPath("$.pending[0].sender").value(w1))
        .andExpect(jsonPath("$.pending[0].target").value(f2));
  }

  // 13 (EXTRA)
  @Test
  void timeoutInExtraIsBadRequest() throws Exception {
    String game = create("\"WOLF\": 1, \"SAM\": 1, \"SEER\": 1, \"FARMER\": 4", 5);
    String sam = userWithRole(game, Role.SAM);
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String f1 = farmers.get(0);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", f1))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", f1))).andExpect(jsonPath("$.subphase").value("VOTE"));
    // the vote: everybody votes Sam, Sam votes the wolf: Sam and the wolf go to ballot 1
    play(wolf, game, vote(wolf, sam)).andExpect(status().isOk());
    play(sam, game, vote(sam, wolf)).andExpect(status().isOk());
    play(seer, game, vote(seer, sam)).andExpect(status().isOk());
    play(f1, game, vote(f1, sam)).andExpect(status().isOk());
    play(farmers.get(1), game, vote(farmers.get(1), sam)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), sam)).andExpect(status().isOk());
    play(farmers.get(3), game, vote(farmers.get(3), sam))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(sam, wolf)));
    // ballot 1: the alive non-candidates vote Sam, the last one sends him to the stake
    play(seer, game, vote(seer, sam)).andExpect(status().isOk());
    play(farmers.get(1), game, vote(farmers.get(1), sam)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), sam)).andExpect(status().isOk());
    play(farmers.get(3), game, vote(farmers.get(3), sam))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(sam));

    // EXTRA has no timer: TIMEOUT is refused, and only Sam may take revenge
    command("mf-p1", game, "TIMEOUT").andExpect(status().isBadRequest());
    play(wolf, game, actions(act(wolf, "REVENGE", f1))).andExpect(status().isBadRequest());
    // Sam sends an empty request: the day closes, round 2 starts with the night
    play(sam, game, "{}")
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
  }
}
