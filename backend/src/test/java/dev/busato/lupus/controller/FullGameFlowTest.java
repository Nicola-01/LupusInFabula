package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.Role;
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
 * Whole games played over HTTP by the master, from the night 1 to the victory: each test is one game
 * with a fixed table and a fixed script of steps. Roles are dealt at random, so the test finds the
 * players by role. Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FullGameFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "c3-master";
  private static final int MAX_PLAYERS = 7;

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= MAX_PLAYERS; i++) signup("c3-p" + i);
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

  /** The players c3-p1..c3-pN in seat order, with the given roles JSON (the inside of the roles object). */
  private String create(int count, String roles) throws Exception {
    String names = IntStream.rangeClosed(1, count)
        .mapToObj(i -> "\"c3-p" + i + "\"")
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

  /** The seats in seat order. */
  private List<GamePlayer> seats(String publicId) {
    Game game = gameRepository.findByPublicId(publicId).orElseThrow();
    return gamePlayerRepository.findSeats(game).stream()
        .sorted(Comparator.comparingInt(GamePlayer::getSeat))
        .toList();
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

  /** Every seat's username in seat order (dead ones too). */
  private List<String> everyone(String publicId) {
    return seats(publicId).stream().map(seat -> seat.getPlayer().getUsername()).toList();
  }

  /** Sets the role of every seat (bySeat[0] = seat 1): the roles are dealt at random, so the test fixes them. */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  private String nameAt(String publicId, int seat) {
    return seats(publicId).stream()
        .filter(gp -> gp.getSeat() == seat)
        .findFirst()
        .orElseThrow()
        .getPlayer()
        .getUsername();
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

  /**
   * A vote where every seat (dead too) votes for the target, except the pairs given as overrides:
   * voter1, target1, voter2, target2, ...
   */
  private String voteAll(String publicId, String target, String... overrides) {
    Map<String, String> except = new HashMap<>();
    for (int i = 0; i < overrides.length; i += 2) except.put(overrides[i], overrides[i + 1]);
    List<String> pairs = new ArrayList<>();
    for (String voter : everyone(publicId)) {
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

  @Test
  void farmersWin_wolvesAreKilledByTheSheriffAndTheStake() throws Exception {
    String game = create(MAX_PLAYERS, "\"WOLF\": 2, \"SEER\": 1, \"KNIGHT\": 1, \"SHERIFF\": 1, \"FARMER\": 2");
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String w1 = wolves.get(0);
    String w2 = wolves.get(1);
    String seer = userWithRole(game, Role.SEER);
    String knight = userWithRole(game, Role.KNIGHT);
    String sheriff = userWithRole(game, Role.SHERIFF);
    String f1 = farmers(game).get(0);
    String f2 = farmers(game).get(1);

    // night 1: the seer looks at W1, the knight protects the seer, the sheriff shoots W2, W1 mauls F1
    step(game, actions(
            action(seer, "INVESTIGATE", w1),
            action(knight, "PROTECT", seer),
            action(sheriff, "SHOT", w2),
            action(w1, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", containsInAnyOrder(w2, f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.insights[0].player").value(seer))
        .andExpect(jsonPath("$.insights[0].target").value(w1))
        .andExpect(jsonPath("$.insights[0].wolf").value(true))
        .andExpect(jsonPath("$.winner", nullValue()));

    // day 1 vote: everyone votes W1, W1 votes F2 -> W1 and F2 go to ballot 1
    step(game, voteAll(game, w1, w1, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.eliminated", nullValue()))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(w1, f2)));

    // ballot 1: the alive non-candidates vote W1 -> W1 dies at the stake at once: no wolves are left
    step(game, votes(seer, w1, knight, w1, sheriff, w1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(w1))
        .andExpect(jsonPath("$.deaths", contains(w1)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    assertStatusWinner(game, "FARMERS");
  }

  @Test
  void wolvesWin_berserkerDiesAndTheWolfEatsTheKnight() throws Exception {
    String game = create(MAX_PLAYERS, "\"WOLF\": 1, \"BERSERKER\": 1, \"SEER\": 1, \"KNIGHT\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String berserker = userWithRole(game, Role.BERSERKER);
    String seer = userWithRole(game, Role.SEER);
    String knight = userWithRole(game, Role.KNIGHT);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);

    // night 1: the knight protects F1, the berserker rages on F1 and F2 (the rage passes the knight, the berserker dies)
    step(game, actions(
            action(knight, "PROTECT", f1),
            action(seer, "INVESTIGATE", berserker),
            action(berserker, "RAGE", f1),
            action(berserker, "RAGE", f2)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", containsInAnyOrder(f1, f2, berserker)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.insights[0].player").value(seer))
        .andExpect(jsonPath("$.insights[0].target").value(berserker))
        .andExpect(jsonPath("$.insights[0].wolf").value(true))
        .andExpect(jsonPath("$.winner", nullValue()));

    // day 1 vote: everyone votes F3, F3 votes the seer -> F3 and the seer go to ballot 1
    step(game, voteAll(game, f3, f3, seer))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(f3, seer)));

    // ballot 1: the wolf and the knight vote F3 -> F3 dies at the stake; the wolf still stands against two
    step(game, votes(wolf, f3, knight, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(f3))
        .andExpect(jsonPath("$.deaths", contains(f3)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // extra: nothing more to add, the day ends
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    // night 2: the knight protects the seer, the seer looks at the wolf, the wolf mauls the knight
    step(game, actions(
            action(knight, "PROTECT", seer),
            action(seer, "INVESTIGATE", wolf),
            action(wolf, "MAUL", knight)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(knight)))
        .andExpect(jsonPath("$.winner").value("WOLVES"));

    assertStatusWinner(game, "WOLVES");
  }

  @Test
  void hamsterWins_immuneToTheWolfUntilTheLastWolfDies() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"HAMSTER\": 1, \"KNIGHT\": 1, \"FARMER\": 2");
    String wolf = userWithRole(game, Role.WOLF);
    String hamster = userWithRole(game, Role.HAMSTER);
    String knight = userWithRole(game, Role.KNIGHT);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);

    // night 1: the knight protects F1, the wolf mauls the hamster: nobody dies
    step(game, actions(action(knight, "PROTECT", f1), action(wolf, "MAUL", hamster)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1 vote: everyone votes the wolf, the wolf votes F1 -> wolf and F1 to ballot 1
    step(game, voteAll(game, wolf, wolf, f1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f1)));

    // ballot 1: hamster, knight and F2 vote the wolf -> the wolf dies at the stake; the hamster wins
    step(game, votes(hamster, wolf, knight, wolf, f2, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(wolf))
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("HAMSTER"));

    assertStatusWinner(game, "HAMSTER");
  }

  @Test
  void jesterWins_hangedByTheFarmers() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"JESTER\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String jester = userWithRole(game, Role.JESTER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);

    // night 1: the wolf mauls F1
    step(game, actions(action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1 vote: everyone votes the jester, the jester votes the wolf -> jester and wolf to ballot 1
    step(game, voteAll(game, jester, jester, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(jester, wolf)));

    // ballot 1: F2 and F3 vote the jester -> he dies at the stake and wins at once, no EXTRA step
    step(game, votes(f2, jester, f3, jester))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eliminated").value(jester))
        .andExpect(jsonPath("$.deaths", contains(jester)))
        .andExpect(jsonPath("$.winner").value("JESTER"));

    assertStatusWinner(game, "JESTER");
  }

  @Test
  void carpenterSavesHimselfOnceThenDies() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"CARPENTER\": 1, \"SEER\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String carpenter = userWithRole(game, Role.CARPENTER);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);

    // night 1: the seer looks at F1, the wolf mauls F1
    step(game, actions(action(seer, "INVESTIGATE", f1), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1 vote: everyone votes the carpenter, he votes the wolf -> carpenter and wolf to ballot 1
    step(game, voteAll(game, carpenter, carpenter, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(carpenter, wolf)));

    // ballot 1: the carpenter goes to the stake, but saves himself with the wood
    step(game, votes(seer, carpenter, f2, carpenter, f3, carpenter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(carpenter));

    // extra: nobody dies, the day ends and the second round starts
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    // night 2: the seer looks at the wolf, the wolf mauls F2
    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", f2)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f2)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 2 vote: the carpenter is voted again, now he dies
    step(game, voteAll(game, carpenter, carpenter, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(carpenter, wolf)));

    // ballot 1: the carpenter has no last chance left: he dies at the stake; the wolf, the seer and F3 are left
    step(game, votes(seer, carpenter, f3, carpenter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(carpenter))
        .andExpect(jsonPath("$.deaths", contains(carpenter)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // extra: nothing more to add, 1 against 2, the game goes on
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.phase").value("NIGHT"));

    assertStatusWinner(game, null);
  }

  @Test
  void kamikazeTakesTheVisitors_thenTheGameGoesOn() throws Exception {
    String game = create(6, "\"WOLF\": 2, \"KAMIKAZE\": 1, \"SEER\": 1, \"FARMER\": 2");
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolf1 = wolves.get(0);
    String kamikaze = userWithRole(game, Role.KAMIKAZE);
    String seer = userWithRole(game, Role.SEER);

    // night 1: the seer looks at the kamikaze, the first wolf mauls him: the visitors die with him
    step(game, actions(action(seer, "INVESTIGATE", kamikaze), action(wolf1, "MAUL", kamikaze)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", containsInAnyOrder(wolf1, kamikaze, seer)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.winner", nullValue()));

    assertStatusWinner(game, null);
  }

  @Test
  void plagueKillsTheLastWolfDuringTheVote() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 3");
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String f1 = farmers(game).get(0);

    // night 1: the spreader anoints the wolf, the wolf mauls F1
    step(game, actions(action(spreader, "PLAGUE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // the master reports the plague during the vote: the last wolf dies, the farmers win at once
    step(game, actions(action(spreader, "PLAGUE", wolf)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    assertStatusWinner(game, "FARMERS");
  }

  @Test
  void plagueKillsTheLastWolfDuringTheBallot() throws Exception {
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
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1 vote: everyone votes F2, F2 votes F3 -> F2 and F3 to ballot 1
    step(game, voteAll(game, f2, f2, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(f2, f3)));

    // ballot 1: the plague on the wolf kills the last wolf before the ballot counts
    step(game, actions(action(spreader, "PLAGUE", wolf)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    assertStatusWinner(game, "FARMERS");
  }

  @Test
  void jesterAtTheStakeWinsBeforeTheExtraPlague() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"JESTER\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 2");
    String wolf = userWithRole(game, Role.WOLF);
    String jester = userWithRole(game, Role.JESTER);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    List<String> farmers = farmers(game);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);

    // night 1: the spreader anoints the wolf, the wolf mauls F1
    step(game, actions(action(spreader, "PLAGUE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1 vote: everyone votes the jester, the jester votes F2 -> jester and F2 to ballot 1
    step(game, voteAll(game, jester, jester, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(jester, f2)));

    // ballot 1: the spreader and the wolf vote the jester -> he dies at the stake and wins at once
    step(game, votes(spreader, jester, wolf, jester))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eliminated").value(jester))
        .andExpect(jsonPath("$.deaths", contains(jester)))
        .andExpect(jsonPath("$.winner").value("JESTER"));

    // the plague comes too late: the game is over, the jester won at the stake
    step(game, actions(action(spreader, "PLAGUE", wolf)))
        .andExpect(status().isConflict());

    assertStatusWinner(game, "JESTER");
  }

  /**
   * Rule 10: the last two candidates are A and B. The plague kills A during the ballot, B is the only
   * candidate left and goes to the stake, and the day ends with the next night.
   */
  @Test
  void lastCandidatesKilledByPlagueEndTheDay() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 4");
    // seats: 1 wolf, 2 spreader, 3 A, 4 B (its right neighbour), 5 C (mauled at night), 6 farmer
    fixRoles(game, Role.WOLF, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> table = everyone(game);
    String wolf = table.get(0);
    String spreader = table.get(1);
    String a = table.get(2);
    String b = table.get(3);
    String c = table.get(4);

    // night 1: the spreader anoints A, the wolf mauls C (the anointed survives the night)
    step(game, actions(action(spreader, "PLAGUE", a), action(wolf, "MAUL", c)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(c)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1 vote: everyone votes A, A votes B, the dead C votes B -> A (4 votes) and B (2) to ballot 1
    step(game, voteAll(game, a, a, b, c, b))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(a, b)));

    // ballot 1: the plague kills A, B is the only candidate left and goes to the stake in the same request
    step(game, actions(action(spreader, "PLAGUE", a)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(a, b)))
        .andExpect(jsonPath("$.eliminated").value(b))
        .andExpect(jsonPath("$.candidates", empty()))
        .andExpect(jsonPath("$.subphase").value("EXTRA"));

    // extra: nothing to add, the day ends: the wolf, the spreader and one farmer remain
    step(game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    assertStatusWinner(game, null);
  }
}
