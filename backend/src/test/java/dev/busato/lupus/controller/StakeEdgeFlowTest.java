package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
 * Day edge cases of the stake and the plague (rules 6, 10, 38, 51): the stake in each ballot, the plague
 * after the stake, the rewind of a game ended at the stake, and the anointing chain skipping a burnt seat.
 * Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StakeEdgeFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "st-master";
  private static final int MAX_PLAYERS = 6;

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= MAX_PLAYERS; i++) signup("st-p" + i);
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

  /** The master creates a game from the body; returns its publicId. */
  private String create(String body) throws Exception {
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

  /** The players st-p1..st-pN in seat order, with the given roles JSON (the inside of the roles object). */
  private String create(int count, String roles) throws Exception {
    String names = IntStream.rangeClosed(1, count)
        .mapToObj(i -> "\"st-p" + i + "\"")
        .collect(Collectors.joining(", "));
    return create("{\"players\": [" + names + "], \"roles\": {" + roles + "}}");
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

  private Game state(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  /** The seats in seat order. */
  private List<GamePlayer> seats(String publicId) {
    Game game = state(publicId);
    return gamePlayerRepository.findSeats(game).stream()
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

  /** A body where every voter in the list votes for the same target. */
  private static String allVote(List<String> voters, String target) {
    List<String> pairs = new ArrayList<>();
    for (String voter : voters) {
      pairs.add(voter);
      pairs.add(target);
    }
    return votes(pairs.toArray(String[]::new));
  }

  /**
   * A vote where every seat (dead too) votes for the target, except the pairs given as overrides:
   * voter1, target1, voter2, target2, ...
   */
  private String voteAll(String publicId, String target, String... overrides) {
    Map<String, String> except = new HashMap<>();
    for (int i = 0; i < overrides.length; i += 2) except.put(overrides[i], overrides[i + 1]);
    List<String> pairs = new ArrayList<>();
    for (GamePlayer seat : seats(publicId)) {
      String voter = seat.getPlayer().getUsername();
      pairs.add(voter);
      pairs.add(except.getOrDefault(voter, target));
    }
    return votes(pairs.toArray(String[]::new));
  }

  /** The master's status must agree with the last response: the winner, or no winner and no end. */
  private void assertStatusWinner(String publicId, String winner) throws Exception {
    var result = mockMvc
        .perform(get("/game/status/" + publicId).session(sessions.get(MASTER)))
        .andExpect(status().isOk());
    if (winner == null) {
      result.andExpect(jsonPath("$.winner", nullValue())).andExpect(jsonPath("$.endedAt", nullValue()));
    } else {
      result.andExpect(jsonPath("$.winner").value(winner)).andExpect(jsonPath("$.endedAt", notNullValue()));
    }
  }

  /**
   * The nearest seat alive from the given index (positions of the seat order, circular) going in the
   * direction (-1 left, +1 right): the dead are skipped.
   */
  private String nearestAlive(String publicId, int index, int direction) {
    List<GamePlayer> table = seats(publicId);
    int n = table.size();
    for (int k = 1; k < n; k++) {
      GamePlayer gp = table.get(Math.floorMod(index + k * direction, n));
      if (gp.getDeathRound() == null) return gp.getPlayer().getUsername();
    }
    throw new IllegalStateException("nobody alive around " + index);
  }

  /** Test 1: a single wolf is burnt in the first ballot: the farmers win in the same request. */
  @Test
  void stakeInBallot1WinsAtOnce() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);

    // night 1: the seer looks at the wolf, the wolf mauls F1
    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day vote: everyone votes the wolf, the wolf votes F2 -> wolf and F2 to ballot 1
    step(game, voteAll(game, wolf, wolf, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f2)));

    // ballot 1: the seer and F3 vote the wolf: the stake decides in this request, the farmers win
    step(game, votes(seer, wolf, f3, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(wolf))
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    assertStatusWinner(game, "FARMERS");
  }

  /**
   * Six seats: the wolf mauls F1, the vote sends the wolf, F2 and F3 (1 vote each) to the ballot. Ballot 1
   * ties the wolf with F2 (seer -> wolf, F4 -> F2), ballot 2 (seer, F3, F4 all vote the wolf) burns the wolf.
   */
  @Test
  void stakeInBallot2WinsAtOnce() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4");
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);
    String f4 = farmers.get(3);

    // night 1: the seer looks at the wolf, the wolf mauls F1
    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)));

    // day vote: the wolf votes F2, F4 votes F3, the others vote the wolf -> wolf, F2 and F3 to ballot 1
    step(game, voteAll(game, wolf, wolf, f2, f4, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f2, f3)));

    // ballot 1: the seer votes the wolf, F4 votes F2 -> tie between the wolf and F2, no stake yet
    step(game, votes(seer, wolf, f4, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_2"))
        .andExpect(jsonPath("$.eliminated", nullValue()))
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f2)));

    // ballot 2: the alive non-candidates (seer, F3, F4) vote the wolf -> burnt in this request, farmers win
    step(game, votes(seer, wolf, f3, wolf, f4, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(wolf))
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    assertStatusWinner(game, "FARMERS");
  }

  /** Rule 51: the plague in EXTRA is instant; the wolf anointed at night dies after the stake and the farmers win. */
  @Test
  void plagueInExtraWinsAtOnce() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);

    // night 1: the spreader anoints the wolf, the wolf mauls F1
    step(game, actions(action(spreader, "PLAGUE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day vote: everyone votes F2, F2 votes F3 -> F2 and F3 to ballot 1
    step(game, voteAll(game, f2, f2, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(f2, f3)));

    // ballot 1: the wolf and the spreader vote F2 -> F2 burnt, the game goes on (1 wolf, 2 others)
    step(game, votes(wolf, f2, spreader, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(f2))
        .andExpect(jsonPath("$.deaths", contains(f2)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // extra: the plague on the wolf is instant, the farmers win
    step(game, actions(action(spreader, "PLAGUE", wolf)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    assertStatusWinner(game, "FARMERS");
  }

  /**
   * Rule 6 and 10: the carpenter saved from the stake is not dead; the spreader's plague in EXTRA kills him
   * anyway. Two different deaths: the stake saves him, the plague does not.
   */
  @Test
  void carpenterSavedThenDiesOfPlague() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"CARPENTER\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 2");
    String wolf = userWithRole(game, Role.WOLF);
    String carpenter = userWithRole(game, Role.CARPENTER);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);

    // night 1: the spreader anoints the carpenter, the wolf mauls F1
    step(game, actions(action(spreader, "PLAGUE", carpenter), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day vote: everyone votes the carpenter, he votes the wolf -> carpenter and wolf to ballot 1
    step(game, voteAll(game, carpenter, carpenter, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(carpenter, wolf)));

    // ballot 1: the spreader and F2 vote the carpenter -> saved by the wood: nobody dies, EXTRA
    step(game, votes(spreader, carpenter, f2, carpenter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(carpenter))
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.winner", nullValue()));
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.LAST_CHANCE).hasSize(1);
    assertThat(isDead(game, carpenter)).isFalse();

    // extra: the plague kills the saved carpenter now
    step(game, actions(action(spreader, "PLAGUE", carpenter)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(carpenter)))
        .andExpect(jsonPath("$.eliminated").value(carpenter))
        .andExpect(jsonPath("$.winner", nullValue()));

    assertThat(isDead(game, carpenter)).isTrue();
    assertStatusWinner(game, null);
  }

  /**
   * Rule 38: the game ended at the stake; PREVIOUS_SUBPHASE goes back to BALLOT_1 (the latest point with
   * something recorded, EXTRA is never a target), reopens the game, and the ballot can be replayed.
   */
  @Test
  void rewindAfterAStakeVictoryReopens() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);

    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk());
    step(game, voteAll(game, wolf, wolf, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    step(game, votes(seer, wolf, f3, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());

    assertStatusWinner(game, null);
    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.BALLOT_1);
    assertThat(isDead(game, wolf)).isFalse();
    assertThat(state(game).getEliminatedSeat()).isNull();
    assertThat(log(game)).noneMatch(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.BALLOT_1);

    // the ballot again, this time F2 is burnt instead of the wolf: the game goes on (1 wolf against 2)
    step(game, votes(seer, f2, f3, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(f2))
        .andExpect(jsonPath("$.deaths", contains(f2)))
        .andExpect(jsonPath("$.winner", nullValue()));

    assertStatusWinner(game, null);
  }

  /**
   * Rule 10 (chain): the spreader anoints A at night; A (with B on his right, B burnt at the stake) dies in
   * EXTRA. The new anointed are the nearest alive seats on each side of A, skipping the dead B.
   */
  @Test
  void chainSkipsTheBurntSeat() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 4");
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    List<GamePlayer> table = seats(game);
    int n = table.size();

    // A and B = A+1 are farmers; L = A-1 is preferably not the wolf
    int a = IntStream.range(0, n)
        .filter(k -> table.get(k).getRole() == Role.FARMER && table.get((k + 1) % n).getRole() == Role.FARMER)
        .boxed()
        .min(Comparator.comparingInt((Integer k) -> table.get(Math.floorMod(k - 1, n)).getRole() == Role.WOLF ? 1 : 0))
        .orElseThrow();
    String aName = table.get(a).getPlayer().getUsername();
    String bName = table.get((a + 1) % n).getPlayer().getUsername();
    // M, the mauled farmer: a farmer at A+2..A+4, so never A, B or L
    String mName = IntStream.of((a + 2) % n, (a + 3) % n, (a + 4) % n)
        .filter(k -> table.get(k).getRole() == Role.FARMER)
        .mapToObj(k -> table.get(k).getPlayer().getUsername())
        .findFirst()
        .orElseThrow();
    // X: the farmer left, alive, not A, B or M
    String xName = farmers(game).stream()
        .filter(f -> !f.equals(aName) && !f.equals(bName) && !f.equals(mName))
        .findFirst()
        .orElseThrow();

    // night 1: the spreader anoints A, the wolf mauls M
    step(game, actions(action(spreader, "PLAGUE", aName), action(wolf, "MAUL", mName)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(mName)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day vote: everyone votes B, B votes X -> B and X to ballot 1
    step(game, voteAll(game, bName, bName, xName))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(bName, xName)));

    // ballot 1: every alive non-candidate (A included) votes B -> B burnt, EXTRA
    List<String> ballotVoters = alive(game).stream()
        .filter(v -> !v.equals(bName) && !v.equals(xName))
        .toList();
    step(game, allVote(ballotVoters, bName))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(bName))
        .andExpect(jsonPath("$.deaths", contains(bName)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // extra: the plague on A kills him now
    step(game, actions(action(spreader, "PLAGUE", aName)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(aName)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // the new anointed: the nearest alive seat on each side of A, B skipped (dead)
    String left = nearestAlive(game, a, -1);
    String right = nearestAlive(game, a, +1);

    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get(MASTER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("PLAGUE"))
        .andExpect(jsonPath("$.actions[0].targets", containsInAnyOrder(left, right)));

    assertStatusWinner(game, null);
  }
}
