package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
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
 * MASTER_FREE fixes after the tests (expected-behavior.md section 5, and the MASTER_FREE rules of section 3): the
 * plague in EXTRA, the anointed who cannot report himself, the anointed chain, and the private insights after the
 * end. Each test runs in a transaction rolled back at the end. The setup and the helpers are the ones of
 * {@link MasterFreeEdgeFlowTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MasterFreeFixesFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  // seven seats: the creator is one of the players
  private static final String[] SEATED = {"fx-boss", "fx-p1", "fx-p2", "fx-p3", "fx-p4", "fx-p5", "fx-p6"};
  private static final String OUTSIDER = "fx-out";
  // setup S: seat 1 spreader, 2 wolf, 3 Sam, 4..7 farmers
  private static final String SETUP_S_ROLES =
      "\"SAM\": 1, \"PLAGUE_SPREADER\": 1, \"WOLF\": 1, \"FARMER\": 4";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    for (String name : SEATED) signup(name);
    signup(OUTSIDER);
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
        "{\"players\": [\"fx-boss\", \"fx-p1\", \"fx-p2\", \"fx-p3\", \"fx-p4\", \"fx-p5\", \"fx-p6\"], "
            + "\"roles\": {" + roles + "}, \"settings\": [\"MASTER_FREE\"]" + timer + "}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get("fx-boss"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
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

  /** POST /game/status/{publicId} with a command, as the given user. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** GET /game/status/{publicId}. */
  private ResultActions statusOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/status/" + publicId).session(sessions.get(user)));
  }

  /** GET /game/insights/{publicId} as the given user. */
  private ResultActions insightsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/insights/" + publicId).session(sessions.get(user)));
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

  /** Every seat, by username, in seat order: index 0 is seat 1 (s1). */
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

  /** Sets the role of every seat (bySeat[0] = seat 1): the roles are dealt at random, so the test fixes them. */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  /** A plague report from one alive player on one anointed. */
  private ResultActions report(String reporter, String game, String anointed) throws Exception {
    return play(reporter, game, actions(act(reporter, "PLAGUE", anointed)));
  }

  /** Setup S: the game with the roles fixed by seat (seat 1 spreader, 2 wolf, 3 Sam, 4..7 farmers). */
  private String setupS() throws Exception {
    String game = create(SETUP_S_ROLES, null);
    fixRoles(game, Role.PLAGUE_SPREADER, Role.WOLF, Role.SAM, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    return game;
  }

  /** Night 1 of setup S: s1 anoints x, the wolf mauls s7; the night resolves and the day starts at the VOTE. */
  private void nightS(String game, List<String> s, String x) throws Exception {
    sleepers(game);
    play(s.get(0), game, actions(act(s.get(0), "PLAGUE", x))).andExpect(status().isOk());
    play(s.get(1), game, actions(act(s.get(1), "MAUL", s.get(6))))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(s.get(6))));
  }

  /**
   * The VOTE of setup S: everybody votes Sam (s7 is dead, he votes too), Sam votes s4. The ballot 1 has Sam and s4.
   */
  private void voteToBallot1S(String game, List<String> s) throws Exception {
    for (int i : new int[] {0, 1, 3, 4, 5, 6}) {
      play(s.get(i), game, vote(s.get(i), s.get(2))).andExpect(jsonPath("$.subphase").value("VOTE"));
    }
    play(s.get(2), game, vote(s.get(2), s.get(3)))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(s.get(2), s.get(3))));
  }

  /** Ballot 1 of setup S: the alive non-candidates (s1, s2, s5, s6) vote Sam; the last one burns him: EXTRA. */
  private void burnSamS(String game, List<String> s) throws Exception {
    for (int i : new int[] {0, 1, 4}) {
      play(s.get(i), game, vote(s.get(i), s.get(2))).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    }
    play(s.get(5), game, vote(s.get(5), s.get(2)))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(s.get(2)));
  }

  /** Setup S from the start of the day up to EXTRA (Sam burnt); the anointed is x. */
  private void toExtraS(String game, List<String> s, String x) throws Exception {
    nightS(game, s, x);
    voteToBallot1S(game, s);
    burnSamS(game, s);
  }

  /** The PLAGUE targets offered to the user by GET /game/actions (one list per PLAGUE option). */
  private List<List<String>> plagueTargetsOf(String user, String game) throws Exception {
    String json = actionsOf(user, game).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return JsonPath.read(json, "$.actions[?(@.type == 'PLAGUE')].targets");
  }

  // 1 (section 5.1): three alive reports (of five) kill the anointed in EXTRA; the day closes with Sam's revenge
  @Test
  void extraPlagueKillsWithThreeOfFive() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    toExtraS(game, s, s.get(4));

    report(s.get(0), game, s.get(4))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", empty()));
    report(s.get(1), game, s.get(4))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", empty()));
    assertThat(isDead(game, s.get(4))).isFalse();

    report(s.get(3), game, s.get(4))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(s.get(4))));
    assertThat(isDead(game, s.get(4))).isTrue();

    // Sam (dead) takes his revenge on s4: the day closes, round 2 starts with the night
    play(s.get(2), game, actions(act(s.get(2), "REVENGE", s.get(3))))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.deaths", contains(s.get(3))));
    assertThat(isDead(game, s.get(3))).isTrue();
  }

  // 2 (section 5.1): a report and a revenge in one request is refused, nothing changes
  @Test
  void extraPlagueAndRevengeInTheSameRequestIsBadRequest() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    toExtraS(game, s, s.get(4));

    play(s.get(2), game, actions(act(s.get(2), "REVENGE", s.get(3)), act(s.get(2), "PLAGUE", s.get(4))))
        .andExpect(status().isBadRequest());
    assertThat(loadGame(game).getSubphase()).isEqualTo(GameSubPhase.EXTRA);
    assertThat(isDead(game, s.get(4))).isFalse();
    assertThat(isDead(game, s.get(3))).isFalse();
  }

  // 3 (section 5.1): the anointed is the last wolf: the reports end the game at once, the revenge is refused
  @Test
  void extraPlagueKillingTheLastWolfEndsTheGameAtOnce() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    toExtraS(game, s, s.get(1));

    report(s.get(0), game, s.get(1)).andExpect(jsonPath("$.winner", nullValue()));
    report(s.get(3), game, s.get(1)).andExpect(jsonPath("$.winner", nullValue()));
    report(s.get(4), game, s.get(1))
        .andExpect(jsonPath("$.deaths", contains(s.get(1))))
        .andExpect(jsonPath("$.winner").value("FARMERS"));
    assertThat(isDead(game, s.get(1))).isTrue();

    statusOf("fx-p1", game)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("FARMERS"))
        .andExpect(jsonPath("$.endedAt").isNotEmpty());

    play(s.get(2), game, actions(act(s.get(2), "REVENGE", s.get(3)))).andExpect(status().isConflict());
  }

  // 4 (section 5.1): the dead cannot report in EXTRA
  @Test
  void deadPlayersCannotReportInExtra() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    toExtraS(game, s, s.get(4));

    report(s.get(2), game, s.get(4)).andExpect(status().is4xxClientError());
    report(s.get(6), game, s.get(4)).andExpect(status().is4xxClientError());
    assertThat(isDead(game, s.get(4))).isFalse();
  }

  // 5 (section 5.1 and 5.2): the chain after a plague death in EXTRA: the new anointed are s4 and s6
  @Test
  void extraChainAfterAPlagueDeath() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    toExtraS(game, s, s.get(4));

    report(s.get(0), game, s.get(4));
    report(s.get(1), game, s.get(4));
    report(s.get(3), game, s.get(4))
        .andExpect(jsonPath("$.deaths", contains(s.get(4))));

    // s1 is alive but is not anointed (s4 and s6 are the neighbours of s5)
    report(s.get(1), game, s.get(0)).andExpect(status().isBadRequest());

    // four alive (s1, s2, s4, s6): more than half is three reports
    report(s.get(0), game, s.get(5)).andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", empty()));
    report(s.get(1), game, s.get(5)).andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", empty()));
    report(s.get(3), game, s.get(5))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(s.get(5))));
    assertThat(isDead(game, s.get(5))).isTrue();
  }

  // 6 (section 5.2): the anointed cannot report himself, and counts among the alive (six: four reports needed)
  @Test
  void anointedCannotReportHimself() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    nightS(game, s, s.get(4));

    play(s.get(4), game, actions(act(s.get(4), "PLAGUE", s.get(4)))).andExpect(status().isBadRequest());

    // six alive (s1..s6): three reports are not more than half of six
    report(s.get(0), game, s.get(4)).andExpect(jsonPath("$.subphase").value("VOTE"));
    report(s.get(1), game, s.get(4)).andExpect(jsonPath("$.subphase").value("VOTE"));
    report(s.get(3), game, s.get(4)).andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, s.get(4))).isFalse();

    report(s.get(5), game, s.get(4))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(s.get(4))));
    assertThat(isDead(game, s.get(4))).isTrue();
  }

  // 7 (section 5.2 and the rule that options and POST validation agree): the anointed is not offered himself
  @Test
  void anointedOptionsDoNotOfferHimself() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    nightS(game, s, s.get(4));

    assertThat(plagueTargetsOf(s.get(4), game)).noneMatch(targets -> targets.contains(s.get(4)));
    assertThat(plagueTargetsOf(s.get(0), game)).anyMatch(targets -> targets.contains(s.get(4)));
  }

  // 8 (section 5.3): after END_GAME the insights stay private: only the seer reads his answer
  @Test
  void masterFreeEndedGameInsightsStayPrivate() throws Exception {
    String game = create("\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5", null);
    // the creator fx-boss is a seated farmer: the seer, the wolf and the victim are the first seats that are not him
    List<String> table = everyone(game);
    List<String> others = table.stream().filter(u -> !u.equals("fx-boss")).toList();
    String seer = others.get(0);
    String wolf = others.get(1);
    String victim = others.get(2);
    fixRoles(
        game,
        table.stream()
            .map(u -> u.equals(seer) ? Role.SEER : u.equals(wolf) ? Role.WOLF : Role.FARMER)
            .toArray(Role[]::new));

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", victim))).andExpect(jsonPath("$.subphase").value("VOTE"));
    command("fx-boss", game, "END_GAME").andExpect(status().isOk());

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].player").value(seer))
        .andExpect(jsonPath("$.insights[0].round").value(1))
        .andExpect(jsonPath("$.insights[0].type").value("INVESTIGATE"))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true));
    insightsOf("fx-boss", game).andExpect(jsonPath("$.insights", empty()));
    insightsOf(wolf, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf(OUTSIDER, game).andExpect(jsonPath("$.insights", empty()));
  }

  // new: a dead farmer (killed in night 1) cannot confirm the night 2: his SLEEP is refused and he has no option
  @Test
  void deadFarmerCannotSleepAtNight() throws Exception {
    String game = setupS();
    List<String> s = everyone(game);
    toExtraS(game, s, s.get(4));
    play(s.get(2), game, actions(act(s.get(2), "REVENGE", s.get(3))))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    play(s.get(6), game, actions(act(s.get(6), "SLEEP", null))).andExpect(status().isBadRequest());
    actionsOf(s.get(6), game).andExpect(jsonPath("$.actions", empty()));
  }
}
