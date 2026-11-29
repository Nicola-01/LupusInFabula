package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
 * Rewinds over a skipped first day (expected-behavior.md section 10, rule 38): PREVIOUS_PHASE and
 * PREVIOUS_SUBPHASE from the night of round 2, the day-1 stake undone, the start of the game, a vote with no
 * votes, a game ended after SKIP_DAY, and two rewinds through a second day. Each test runs in a transaction
 * rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RewindSkipDayFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "rsd-master";
  private static final int MAX_PLAYERS = 8;

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= MAX_PLAYERS; i++) signup("rsd-p" + i);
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

  /** The master creates a game with the players rsd-p1..rsd-pCount and the given roles JSON; returns its publicId. */
  private String create(int count, String roles) throws Exception {
    String names = IntStream.rangeClosed(1, count)
        .mapToObj(i -> "\"rsd-p" + i + "\"")
        .collect(Collectors.joining(", "));
    String body = "{\"players\": [" + names + "], \"roles\": {" + roles + "}}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(MASTER))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    // as in production: the following reads come from the database
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** FIVE: a seer, a wolf, three farmers. */
  private String five() throws Exception {
    return create(5, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3");
  }

  /** EIGHT: two wolves, a seer, five farmers. */
  private String eight() throws Exception {
    return create(8, "\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 5");
  }

  /** POST /game/actions/{publicId} as the given user. */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** The master plays one step. */
  private ResultActions step(String publicId, String body) throws Exception {
    return play(MASTER, publicId, body);
  }

  /** POST /game/status/{publicId} as the master, with the command. */
  private ResultActions command(String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(MASTER))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** GET /game/logs/{publicId} as the master. */
  private ResultActions logAsMaster(String publicId) throws Exception {
    return mockMvc.perform(get("/game/logs/" + publicId).session(sessions.get(MASTER)))
        .andExpect(status().isOk());
  }

  /** GET /game/players/{publicId} as the master. */
  private ResultActions playersAsMaster(String publicId) throws Exception {
    return mockMvc.perform(get("/game/players/" + publicId).session(sessions.get(MASTER)))
        .andExpect(status().isOk());
  }

  private Game state(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  /** The seats in seat order. */
  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(state(publicId)).stream()
        .sorted(Comparator.comparingInt(GamePlayer::getSeat))
        .toList();
  }

  private List<GameAction> log(String publicId) {
    return gameActionRepository.findLog(state(publicId));
  }

  /** Usernames of the seats with the role, in seat order. */
  private List<String> usersWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  private String userWithRole(String publicId, Role role) {
    return usersWithRole(publicId, role).get(0);
  }

  /** The farmers' usernames in seat order. */
  private List<String> farmers(String publicId) {
    return usersWithRole(publicId, Role.FARMER);
  }

  /** The usernames of the seats still alive, in seat order. */
  private List<String> alive(String publicId) {
    return seats(publicId).stream()
        .filter(seat -> seat.getDeathRound() == null)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  private boolean isDead(String publicId, String username) {
    return seats(publicId).stream()
        .filter(seat -> seat.getPlayer().getUsername().equals(username))
        .findFirst()
        .orElseThrow()
        .getDeathRound() != null;
  }

  /** One engine action as JSON. */
  private static String action(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": \"%s\"}".formatted(actor, type, target);
  }

  /** A body with the actions, given as already formatted items. */
  private static String actions(String... items) {
    return "{\"actions\": [" + String.join(", ", items) + "]}";
  }

  /** A body with votes, given as pairs of usernames: voter1, target1, voter2, target2, ... */
  private static String votes(String... pairs) {
    List<String> items = new ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2) {
      items.add("{\"voter\": \"%s\", \"target\": \"%s\"}".formatted(pairs[i], pairs[i + 1]));
    }
    return "{\"votes\": [" + String.join(", ", items) + "]}";
  }

  /** FIVE night 1: the seer looks at the wolf, the wolf mauls the first farmer (he dies). */
  private String nightOne(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    return actions(action(userWithRole(publicId, Role.SEER), "INVESTIGATE", wolf),
        action(wolf, "MAUL", farmers(publicId).get(0)));
  }

  /** FIVE day 1 vote: everyone votes the wolf, the wolf votes the second farmer: candidates [wolf, f2]. */
  private String standardVote(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    String seer = userWithRole(publicId, Role.SEER);
    List<String> farmers = farmers(publicId);
    return votes(seer, wolf, farmers.get(0), wolf, farmers.get(1), wolf, farmers.get(2), wolf,
        wolf, farmers.get(1));
  }

  /** FIVE ballot 1: the seer and the third farmer send the second farmer to the stake. */
  private String ballotSendsSecondFarmer(String publicId) {
    List<String> farmers = farmers(publicId);
    return votes(userWithRole(publicId, Role.SEER), farmers.get(1), farmers.get(2), farmers.get(1));
  }

  /** FIVE: night 1, day 1 voted to ballot 1, the second farmer staked: the game is in EXTRA. */
  private void dayOneStaked(String publicId) throws Exception {
    step(publicId, nightOne(publicId)).andExpect(status().isOk());
    step(publicId, standardVote(publicId)).andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    step(publicId, ballotSendsSecondFarmer(publicId)).andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"));
  }

  /** Test 1: night 1 played, SKIP_DAY, round 2 night with no actions: PREVIOUS_PHASE goes to the day 1 vote. */
  @Test
  void previousPhaseFromRound2NightGoesToDay1Vote() throws Exception {
    String game = five();
    String victim = farmers(game).get(0);
    step(game, nightOne(game)).andExpect(status().isOk());
    command(game, "SKIP_DAY").andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"));

    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    logAsMaster(game).andExpect(jsonPath("$[?(@.round == 1 && @.type == 'MAUL')]").isNotEmpty());
    assertThat(isDead(game, victim)).isTrue();
  }

  /** Test 2: the same as test 1 with PREVIOUS_SUBPHASE. */
  @Test
  void previousSubphaseFromRound2NightGoesToDay1Vote() throws Exception {
    String game = five();
    String victim = farmers(game).get(0);
    step(game, nightOne(game)).andExpect(status().isOk());
    command(game, "SKIP_DAY").andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"));

    command(game, "PREVIOUS_SUBPHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    logAsMaster(game).andExpect(jsonPath("$[?(@.round == 1 && @.type == 'MAUL')]").isNotEmpty());
    assertThat(isDead(game, victim)).isTrue();
  }

  /** Test 3: day 1 staked (ballot, EXTRA closed), round 2 night: PREVIOUS_PHASE undoes the day 1 votes and the stake. */
  @Test
  void previousPhaseUndoesDayOneVotesAndTheStake() throws Exception {
    String game = five();
    String victim = farmers(game).get(0);
    String staked = farmers(game).get(1);
    dayOneStaked(game);
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    assertThat(isDead(game, staked)).isTrue();

    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    assertThat(isDead(game, staked)).isFalse();
    assertThat(isDead(game, victim)).isTrue();
    playersAsMaster(game).andExpect(jsonPath("$[?(@.username == '%s')].dead".formatted(staked)).value(contains(false)));
    logAsMaster(game)
        .andExpect(jsonPath("$[?(@.round == 1 && @.type == 'VOTE')]").isEmpty())
        .andExpect(jsonPath("$[?(@.round == 1 && @.type == 'MAUL')]").isNotEmpty());
  }

  /** Test 4: the same as test 3 with PREVIOUS_SUBPHASE: back to the last ballot of day 1, EXTRA undone. */
  @Test
  void previousSubphaseUndoesTheStakeAndKeepsBallot1() throws Exception {
    String game = five();
    String staked = farmers(game).get(1);
    dayOneStaked(game);
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    command(game, "PREVIOUS_SUBPHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));

    assertThat(isDead(game, staked)).isFalse();
    assertThat(state(game).getEliminatedSeat()).isNull();
    // the target is the start of ballot 1: its votes and the stake (EXTRA) are deleted, the vote stays
    assertThat(log(game)).noneMatch(a -> a.getSubphase() == GameSubPhase.BALLOT_1 || a.getSubphase() == GameSubPhase.EXTRA);
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.VOTE)
        .hasSize(5);
  }

  /** Test 5: nothing recorded yet (round 1 night): both rewinds are refused with "Nothing to undo". */
  @Test
  void rewindAtTheStartOfTheGameIsRefused() throws Exception {
    String game = five();

    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("Nothing to undo")));
    command(game, "PREVIOUS_SUBPHASE")
        .andExpect(status().isBadRequest())
        .andExpect(content().string(containsString("Nothing to undo")));
    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
  }

  /** Test 6 (PREVIOUS_PHASE): round 1 vote with no votes yet goes back to the night 1, which is erased. */
  @Test
  void previousPhaseFromAnEmptyDayOneVoteGoesToNightOne() throws Exception {
    String game = five();
    String victim = farmers(game).get(0);
    step(game, nightOne(game)).andExpect(status().isOk());
    assertThat(isDead(game, victim)).isTrue();

    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    assertThat(isDead(game, victim)).isFalse();
    assertThat(log(game)).isEmpty();
  }

  /** Test 6 (PREVIOUS_SUBPHASE): the same as above, in a separate game. */
  @Test
  void previousSubphaseFromAnEmptyDayOneVoteGoesToNightOne() throws Exception {
    String game = five();
    String victim = farmers(game).get(0);
    step(game, nightOne(game)).andExpect(status().isOk());
    assertThat(isDead(game, victim)).isTrue();

    command(game, "PREVIOUS_SUBPHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    assertThat(isDead(game, victim)).isFalse();
    assertThat(log(game)).isEmpty();
  }

  /** Test 7: a game ended with END_GAME after SKIP_DAY, in round 2 night: PREVIOUS_PHASE reopens it at day 1 vote. */
  @Test
  void previousPhaseReopensAGameEndedAfterSkipDay() throws Exception {
    String game = five();
    step(game, nightOne(game)).andExpect(status().isOk());
    command(game, "SKIP_DAY").andExpect(status().isOk());
    command(game, "END_GAME")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("DRAW"));

    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.endedAt", nullValue()));
    assertThat(state(game).getEndedAt()).isNull();
    assertThat(state(game).getWinner()).isNull();
  }

  /**
   * Test 8: two days, the first one skipped. SKIP_DAY is only for round 1 (rule 37), so the second day is
   * played: it stakes a wolf (the game goes on, there is one wolf left against four). Night 1, SKIP_DAY,
   * night 2, day 2 staked, round 3 night. Then three rewinds walk back: day 2, night 2, day 1.
   */
  @Test
  void rewindsWalkBackThroughTwoDays() throws Exception {
    String game = eight();
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolf1 = wolves.get(0);
    String wolf2 = wolves.get(1);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    String f0 = farmers.get(0);
    String f1 = farmers.get(1);
    String f2 = farmers.get(2);
    String f3 = farmers.get(3);
    String f4 = farmers.get(4);

    // night 1: F0 dies; day 1 skipped
    step(game, actions(action(seer, "INVESTIGATE", wolf1), action(wolf1, "MAUL", f0)))
        .andExpect(status().isOk());
    command(game, "SKIP_DAY").andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    // night 2: F1 dies; day 2 vote: everyone alive votes wolf 1, wolf 1 votes F2
    step(game, actions(action(seer, "INVESTIGATE", wolf1), action(wolf1, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    step(game, votes(seer, wolf1, f0, wolf1, f1, wolf1, f2, wolf1, f3, wolf1, f4, wolf1, wolf2, wolf1, wolf1, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf1, f2)));
    step(game, votes(seer, wolf1, f3, wolf1, f4, wolf1, wolf2, wolf1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(wolf1));
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(3))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    assertThat(isDead(game, wolf1)).isTrue();

    // round 3 night -> round 2 vote: day 2 is undone, wolf 1 is alive again, night 2 stays
    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, wolf1)).isFalse();
    assertThat(isDead(game, f1)).isTrue();
    assertThat(log(game)).filteredOn(a -> a.getRound() == 2 && a.getType() == ActionType.MAUL).hasSize(1);

    // round 2 vote -> round 2 night: night 2 is undone, F1 is alive again
    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    assertThat(isDead(game, f1)).isFalse();
    assertThat(log(game)).filteredOn(a -> a.getRound() == 2).isEmpty();
    assertThat(log(game)).filteredOn(a -> a.getRound() == 1 && a.getType() == ActionType.MAUL).hasSize(1);

    // round 2 night -> round 1 vote: the skipped day is a rewind point, night 1 stays
    command(game, "PREVIOUS_PHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, f0)).isTrue();
    assertThat(alive(game)).doesNotContain(f0);
    assertThat(log(game)).filteredOn(a -> a.getRound() == 1 && a.getType() == ActionType.MAUL).hasSize(1);
  }
}
