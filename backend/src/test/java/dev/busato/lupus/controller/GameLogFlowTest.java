package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
 * GET /game/logs/{publicId} (expected-behavior.md section 8): the log filtered per viewer, the day plague without
 * its actor, the SLEEP that never appears, the replay order, and the deathSubphase of the seats. Each test runs in
 * a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameLogFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "glg-master";
  private static final String VISITOR = "glg-visitor";
  private static final String BOSS = "glg-boss";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    signup(VISITOR);
    signup(BOSS);
    for (int i = 1; i <= 8; i++) signup("glg-p" + i);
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

  /** A game with a master (not seated) and the players glg-p1..glg-pCount; returns its publicId. */
  private String create(int count, String roles) throws Exception {
    String names = IntStream.rangeClosed(1, count)
        .mapToObj(i -> "\"glg-p" + i + "\"")
        .collect(Collectors.joining(", "));
    String body = "{\"players\": [" + names + "], \"roles\": {" + roles + "}}";
    return createFrom(MASTER, body);
  }

  /** A MASTER_FREE game: the creator BOSS is seated, with the players glg-p1..glg-p6. */
  private String createMasterFree(String roles) throws Exception {
    String body = "{\"players\": [\"glg-boss\", \"glg-p1\", \"glg-p2\", \"glg-p3\", \"glg-p4\", \"glg-p5\", \"glg-p6\"], "
        + "\"roles\": {" + roles + "}, \"settings\": [\"MASTER_FREE\"]}";
    return createFrom(BOSS, body);
  }

  private String createFrom(String creator, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(creator))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    // as in production: the following reads come from the database
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** Sets the role of every seat (bySeat[0] = seat 1): the roles are dealt at random, so the test fixes them. */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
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

  /** The usernames in seat order: index 0 is seat 1. */
  private List<String> table(String publicId) {
    return seats(publicId).stream().map(gp -> gp.getPlayer().getUsername()).toList();
  }

  /** POST /game/actions/{publicId} as the given user (the master in a game with a master). */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** The master plays one step. */
  private ResultActions step(String publicId, String body) throws Exception {
    return play(MASTER, publicId, body);
  }

  /** POST /game/status/{publicId} as the given user, with the command. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** Every living seat without a night power confirms SLEEP (MASTER_FREE): the night closes when all have confirmed. */
  private void sleepers(String publicId) throws Exception {
    for (String user : table(publicId)) {
      String json = mockMvc.perform(get("/game/actions/" + publicId).session(sessions.get(user)))
          .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
      List<?> sleep = JsonPath.read(json, "$.actions[?(@.type == 'SLEEP')]");
      if (sleep.isEmpty()) continue;
      play(user, publicId, actions(act(user, "SLEEP", null))).andExpect(status().isOk());
    }
  }

  /** One engine action as JSON; target null = no target. */
  private static String act(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": %s}"
        .formatted(actor, type, target == null ? "null" : "\"" + target + "\"");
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
    for (String voter : table(publicId)) {
      pairs.add(voter);
      pairs.add(except.getOrDefault(voter, target));
    }
    return votes(pairs.toArray(String[]::new));
  }

  /** GET /game/logs/{publicId}: as the given user, or anonymous when user is null. */
  private MvcResult log(String user, String publicId) throws Exception {
    var request = get("/game/logs/" + publicId);
    if (user != null) request.session(sessions.get(user));
    return mockMvc.perform(request).andExpect(status().isOk()).andReturn();
  }

  /** The rows of the log as seen by the user (null = anonymous): each row is a map of the JSON fields. */
  private List<Map<String, Object>> rows(String user, String publicId) throws Exception {
    return JsonPath.read(log(user, publicId).getResponse().getContentAsString(), "$");
  }

  /** The rows of the given phase name (NIGHT or DAY). */
  private static List<Map<String, Object>> inPhase(List<Map<String, Object>> rows, String phase) {
    return rows.stream().filter(row -> phase.equals(row.get("phase"))).toList();
  }

  /** The rows of the given action type. */
  private static List<Map<String, Object>> ofType(List<Map<String, Object>> rows, String type) {
    return rows.stream().filter(row -> type.equals(row.get("type"))).toList();
  }

  /**
   * Night 1 of the six-seat game (seat 1 wolf, seat 2 seer, seats 3..6 farmers): the seer looks at the wolf, the
   * wolf mauls seat 3. Then the day vote: everybody votes seat 1, except seat 1 -> seat 4 and seat 5 -> seat 6.
   */
  private void nightOneAndDayVote(String game, List<String> s) throws Exception {
    step(game, actions(act(s.get(1), "INVESTIGATE", s.get(0)), act(s.get(0), "MAUL", s.get(2))))
        .andExpect(status().isOk());
    step(game, voteAll(game, s.get(0), s.get(0), s.get(3), s.get(4), s.get(5))).andExpect(status().isOk());
  }

  /** The game of the six seats: seat 1 wolf, seat 2 seer, seats 3..6 farmers; the master is not seated. */
  private String sixSeatGame() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4");
    fixRoles(game, Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    return game;
  }

  /**
   * The carpenter game (5 players, master not seated): seat 1 wolf, seat 2 carpenter, seat 3 spreader, seats 4 and
   * 5 farmers. Night 1: the spreader anoints the carpenter, the wolf mauls seat 4. Day: the carpenter goes to
   * ballot 1, is saved by the wood, and the spreader's plague in EXTRA kills him (no winner, the game goes on).
   */
  private String carpenterGame() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"CARPENTER\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 2");
    fixRoles(game, Role.WOLF, Role.CARPENTER, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    step(game, actions(act(s.get(2), "PLAGUE", s.get(1)), act(s.get(0), "MAUL", s.get(3))))
        .andExpect(status().isOk());
    step(game, voteAll(game, s.get(1), s.get(1), s.get(0))).andExpect(status().isOk());
    step(game, votes(s.get(2), s.get(1), s.get(4), s.get(1))).andExpect(status().isOk());
    step(game, actions(act(s.get(2), "PLAGUE", s.get(1)))).andExpect(status().isOk());
    return game;
  }

  // 1
  @Test
  void unknownGameIsNotFound_anonymousAndLoggedIn() throws Exception {
    mockMvc.perform(get("/game/logs/no-such-game-glg")).andExpect(status().isNotFound());
    mockMvc.perform(get("/game/logs/no-such-game-glg").session(sessions.get(MASTER)))
        .andExpect(status().isNotFound());
  }

  // 2
  @Test
  void anonymousCanReadTheLogOfAnExistingGame() throws Exception {
    String game = sixSeatGame();
    mockMvc.perform(get("/game/logs/" + game)).andExpect(status().isOk());
  }

  // 3
  @Test
  void viewersSeeOnlyWhatTheirRoleAllows() throws Exception {
    String game = sixSeatGame();
    List<String> s = table(game);
    nightOneAndDayVote(game, s);

    // the master sees everything, the night included, with blocked and seenWolf stored
    List<Map<String, Object>> master = rows(MASTER, game);
    assertThat(inPhase(master, "NIGHT")).hasSize(2);
    assertThat(master).allMatch(row -> row.get("blocked") != null);
    assertThat(ofType(master, "INVESTIGATE")).singleElement()
        .satisfies(row -> assertThat(row.get("seenWolf")).isEqualTo(true));

    // anonymous and a visitor (logged in, not in the game): only the day rows, no hidden fields
    for (List<Map<String, Object>> view : List.of(rows(null, game), rows(VISITOR, game))) {
      assertThat(inPhase(view, "NIGHT")).isEmpty();
      assertThat(view).isNotEmpty().allMatch(row -> row.get("actor") != null);
      assertThat(view).allMatch(row -> row.get("blocked") == null && row.get("seenWolf") == null);
    }

    // the seer sees his own night row (seenWolf hidden) and all the day rows, but not the wolf's maul
    List<Map<String, Object>> seer = rows(s.get(1), game);
    assertThat(ofType(seer, "INVESTIGATE")).singleElement()
        .satisfies(row -> assertThat(row.get("seenWolf")).isNull());
    assertThat(ofType(seer, "MAUL")).isEmpty();
    assertThat(ofType(seer, "VOTE")).hasSameSizeAs(ofType(master, "VOTE"));

    // a plain farmer sees no night row at all
    assertThat(inPhase(rows(s.get(3), game), "NIGHT")).isEmpty();
  }

  // 4
  @Test
  void packMembersSeeEachOthersNightActions() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"BERSERKER\": 1, \"SEER\": 1, \"FARMER\": 3");
    fixRoles(game, Role.WOLF, Role.BERSERKER, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String wolf = s.get(0);
    String berserker = s.get(1);
    String seer = s.get(2);
    String otherFarmer = s.get(3);
    String farmer = s.get(4);

    step(game, actions(act(wolf, "MAUL", farmer), act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());

    // the other pack member sees the wolf's maul
    assertThat(ofType(rows(berserker, game), "MAUL")).singleElement()
        .satisfies(row -> assertThat(row.get("actor")).isEqualTo(wolf));
    // the seer and the mason do not
    for (String user : List.of(seer, otherFarmer)) {
      assertThat(ofType(rows(user, game), "MAUL")).as(user).isEmpty();
    }
  }

  // 4 (giuda)
  @Test
  void giudaDoesNotSeeThePacksNightActions() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"GIUDA\": 1, \"SEER\": 1, \"FARMER\": 3");
    fixRoles(game, Role.WOLF, Role.GIUDA, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    step(game, actions(act(s.get(0), "MAUL", s.get(4)), act(s.get(2), "INVESTIGATE", s.get(0))))
        .andExpect(status().isOk());

    assertThat(ofType(rows(s.get(1), game), "MAUL")).isEmpty();
  }

  // 5
  @Test
  void sleepNeverAppearsInTheLog() throws Exception {
    String game = createMasterFree("\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5");
    fixRoles(game, Role.FARMER, Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String wolf = s.get(1);
    String seer = s.get(2);
    sleepers(game);
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", s.get(3)))).andExpect(jsonPath("$.subphase").value("VOTE"));

    assertThat(rows(null, game)).noneMatch(row -> "SLEEP".equals(row.get("type")));
    assertThat(rows(BOSS, game)).noneMatch(row -> "SLEEP".equals(row.get("type")));

    // after the end, for everybody
    command(BOSS, game, "END_GAME").andExpect(status().isOk());
    assertThat(rows(null, game)).isNotEmpty().noneMatch(row -> "SLEEP".equals(row.get("type")));
    assertThat(rows(MASTER, game)).noneMatch(row -> "SLEEP".equals(row.get("type")));
  }

  // 6
  @Test
  void dayPlagueHidesItsSpreaderFromNonMasters() throws Exception {
    String game = carpenterGame();
    List<String> s = table(game);
    String spreader = s.get(2);
    String carpenter = s.get(1);

    // the game goes on: the plague in EXTRA is a day row
    assertThat(state(game).getEndedAt()).isNull();

    List<Map<String, Object>> dayPlague = ofType(inPhase(rows(null, game), "DAY"), "PLAGUE");
    assertThat(dayPlague).singleElement().satisfies(row -> {
      assertThat(row.get("actor")).isNull();
      assertThat(row.get("target")).isEqualTo(carpenter);
    });

    // a player sees the same, and the master sees the spreader
    assertThat(ofType(inPhase(rows(s.get(3), game), "DAY"), "PLAGUE")).singleElement()
        .satisfies(row -> assertThat(row.get("actor")).isNull());
    assertThat(ofType(inPhase(rows(MASTER, game), "DAY"), "PLAGUE")).singleElement()
        .satisfies(row -> assertThat(row.get("actor")).isEqualTo(spreader));
  }

  // 7
  @Test
  void afterTheEndEveryoneSeesEverything() throws Exception {
    String game = carpenterGame();
    List<String> s = table(game);
    command(MASTER, game, "END_GAME").andExpect(status().isOk());

    for (String user : java.util.Arrays.asList(null, VISITOR, s.get(3))) {
      List<Map<String, Object>> view = rows(user, game);
      assertThat(inPhase(view, "NIGHT")).isNotEmpty();
      assertThat(view).allMatch(row -> row.get("blocked") != null);
      assertThat(ofType(view, "INVESTIGATE")).allMatch(row -> row.get("seenWolf") != null);
      assertThat(ofType(view, "PLAGUE")).allMatch(row -> row.get("actor") != null);
    }
  }

  // 8
  @Test
  void masterFreeMasterIsFilteredLikeAPlayer() throws Exception {
    String game = createMasterFree("\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5");
    fixRoles(game, Role.FARMER, Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String boss = s.get(0);
    String wolf = s.get(1);
    String seer = s.get(2);
    sleepers(game);
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", s.get(3)))).andExpect(jsonPath("$.subphase").value("VOTE"));

    // the boss (seated, a farmer) is a player: no one else's night row, no hidden fields
    List<Map<String, Object>> bossView = rows(boss, game);
    assertThat(inPhase(bossView, "NIGHT")).isEmpty();
    assertThat(bossView).allMatch(row -> row.get("blocked") == null && row.get("seenWolf") == null);
  }

  // 9
  @Test
  void rowsAreInReplayOrderByRound() throws Exception {
    String game = carpenterGame();
    List<String> s = table(game);
    // the plague keeps EXTRA open: an empty request closes the day, then night 2 starts
    step(game, actions()).andExpect(status().isOk());
    step(game, actions(act(s.get(0), "MAUL", s.get(4)), act(s.get(2), "PLAGUE", s.get(4))))
        .andExpect(status().isOk());

    List<Map<String, Object>> rows = rows(MASTER, game);
    List<Integer> rounds = rows.stream().map(row -> (Integer) row.get("round")).toList();
    assertThat(rounds).isSorted();
    assertThat(rounds).contains(1);
    assertThat(rounds.get(0)).isEqualTo(1);
  }

  // 10
  @Test
  void seatsCarryTheDeathSubphase() throws Exception {
    String game = carpenterGame();
    List<String> s = table(game);
    List<Map<String, Object>> seats = JsonPath.read(
        mockMvc.perform(get("/game/players/" + game)).andExpect(status().isOk()).andReturn()
            .getResponse().getContentAsString(),
        "$");
    // seat 4 died at night, the carpenter in EXTRA (the plague), the living have no death subphase
    assertThat(seats.get(3)).containsEntry("deathSubphase", "NIGHT");
    assertThat(seats.get(1)).containsEntry("deathSubphase", "EXTRA");
    assertThat(seats.get(0)).containsEntry("deathSubphase", null);
    assertThat(seats.get(4)).containsEntry("deathSubphase", null);
  }

  // 10 (rule 58): a stake decided at a ballot is still deathSubphase EXTRA
  @Test
  void stakeDecidedAtTheFirstBallotHasDeathSubphaseExtra() throws Exception {
    String game = sixSeatGame();
    List<String> s = table(game);
    step(game, actions(act(s.get(1), "INVESTIGATE", s.get(0)), act(s.get(0), "MAUL", s.get(2))))
        .andExpect(status().isOk());
    // ballot 1 candidates: the wolf (seat 1), seat 4 and seat 6
    step(game, voteAll(game, s.get(0), s.get(0), s.get(3), s.get(4), s.get(5)))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(s.get(0), s.get(3), s.get(5))));
    // two non-candidates vote the wolf: a single top, the wolf is staked in ballot 1
    step(game, votes(s.get(1), s.get(0), s.get(4), s.get(0)))
        .andExpect(jsonPath("$.eliminated").value(s.get(0)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    List<Map<String, Object>> seats = JsonPath.read(
        mockMvc.perform(get("/game/players/" + game)).andExpect(status().isOk()).andReturn()
            .getResponse().getContentAsString(),
        "$");
    assertThat(seats.get(0)).containsEntry("deathSubphase", "EXTRA");
  }

  /** The pack game of the tests below (6 seats): seat 1 wolf, seat 2 berserker, seat 3 seer, seats 4..6 farmers. */
  private String wolfAndBerserkerGame() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"BERSERKER\": 1, \"SEER\": 1, \"FARMER\": 3");
    fixRoles(game, Role.WOLF, Role.BERSERKER, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER);
    return game;
  }

  // 11 (rule 57): a dorky who joins the pack by pointing a wolf reads the pack's night rows from before he joined
  @Test
  void dorkyJoiningThePackSeesTheOlderPackNightRows() throws Exception {
    String game = create(8, "\"WOLF\": 1, \"DORKY\": 1, \"SEER\": 1, \"FARMER\": 5");
    fixRoles(game, Role.WOLF, Role.DORKY, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String wolf = s.get(0);
    String dorky = s.get(1);
    String seer = s.get(2);

    // night 1: the wolf mauls seat 4; the dorky points at the seer (not a wolf-side seat), so he does not join
    step(game, actions(act(wolf, "MAUL", s.get(3)), act(seer, "INVESTIGATE", wolf), act(dorky, "POINT", seer)))
        .andExpect(status().isOk());
    // day 1: everybody votes seat 5, seat 5 votes seat 6 -> seats 5 and 6 go to ballot 1; the others vote seat 5
    step(game, voteAll(game, s.get(4), s.get(4), s.get(5))).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    // a plain stake: nothing can happen after it, round 2 night at once
    step(game, votes(wolf, s.get(4), dorky, s.get(4), seer, s.get(4), s.get(6), s.get(4), s.get(7), s.get(4)))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.eliminated").value(s.get(4)));

    // before joining, the dorky reads no pack night row
    assertThat(ofType(rows(dorky, game), "MAUL")).isEmpty();

    // night 2: the dorky points at the wolf and joins the pack; the wolf mauls seat 6
    step(game, actions(act(dorky, "POINT", wolf), act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", s.get(5))))
        .andExpect(status().isOk());

    List<Map<String, Object>> dorkyMauls = ofType(inPhase(rows(dorky, game), "NIGHT"), "MAUL");
    assertThat(dorkyMauls).extracting(row -> row.get("round")).containsExactly(1, 2);
    assertThat(dorkyMauls).allMatch(row -> wolf.equals(row.get("actor")));
    assertThat(inPhase(rows(dorky, game), "NIGHT")).allMatch(row -> row.get("blocked") == null && row.get("seenWolf") == null);
    assertThat(state(game).getEndedAt()).isNull();
  }

  // 12 (rule 57): a pack member keeps seeing the night rows of a pack mate who is dead now
  @Test
  void packMemberSeesTheNightRowsOfADeadPackMate() throws Exception {
    String game = wolfAndBerserkerGame();
    List<String> s = table(game);
    String wolf = s.get(0);
    String berserker = s.get(1);
    String seer = s.get(2);

    // night 1: the berserker mauls seat 4 (the pack's attack), the seer looks at the wolf
    step(game, actions(act(berserker, "MAUL", s.get(3)), act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    // day 1: the berserker and the wolf go to ballot 1; the others vote the berserker -> he dies at the stake
    step(game, voteAll(game, berserker, berserker, wolf)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    // a plain stake: round 2 night at once
    step(game, votes(seer, berserker, s.get(4), berserker, s.get(5), berserker))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.eliminated").value(berserker));

    List<Map<String, Object>> wolfView = rows(wolf, game);
    // no illusionist or kamikaze in the deck: the maul is collective, its actor is the lowest living wolf-capable seat
    // and the row lists the pack alive that night
    assertThat(ofType(inPhase(wolfView, "NIGHT"), "MAUL")).singleElement()
        .satisfies(row -> {
          assertThat(row.get("actor")).isEqualTo(wolf);
          assertThat((List<String>) row.get("actors")).containsExactlyInAnyOrder(wolf, berserker);
        });
    assertThat(inPhase(wolfView, "NIGHT")).allMatch(row -> row.get("blocked") == null && row.get("seenWolf") == null);
    assertThat(state(game).getEndedAt()).isNull();
  }

  // 13 (rule 57): a dead wolf keeps seeing the pack's new night actions
  @Test
  void deadWolfSeesTheNewPackNightActions() throws Exception {
    String game = wolfAndBerserkerGame();
    List<String> s = table(game);
    String wolf = s.get(0);
    String berserker = s.get(1);
    String seer = s.get(2);

    // night 1: the wolf mauls seat 4, the seer looks at the wolf
    step(game, actions(act(wolf, "MAUL", s.get(3)), act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    // day 1: the wolf and the seer go to ballot 1; the other living seats vote the wolf -> he dies at the stake
    step(game, voteAll(game, wolf, wolf, seer)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    // a plain stake: round 2 night at once
    step(game, votes(berserker, wolf, s.get(4), wolf, s.get(5), wolf))
        .andExpect(jsonPath("$.eliminated").value(wolf))
        .andExpect(jsonPath("$.round").value(2));

    // night 2: the berserker, the only pack member alive, mauls seat 5; the seer looks at nobody's wolf now
    step(game, actions(act(berserker, "MAUL", s.get(4)), act(seer, "INVESTIGATE", berserker)))
        .andExpect(status().isOk());

    List<Map<String, Object>> wolfView = rows(wolf, game);
    assertThat(ofType(inPhase(wolfView, "NIGHT"), "MAUL")).extracting(row -> row.get("round")).containsExactly(1, 2);
    assertThat(ofType(inPhase(wolfView, "NIGHT"), "MAUL").get(1).get("actor")).isEqualTo(berserker);
    assertThat(inPhase(wolfView, "NIGHT")).allMatch(row -> row.get("blocked") == null && row.get("seenWolf") == null);
    assertThat(state(game).getEndedAt()).isNull();
  }

  /** GET /game/players/{publicId}: as the given user, or anonymous when user is null. */
  private List<Map<String, Object>> seatsJson(String user, String publicId) throws Exception {
    var request = get("/game/players/" + publicId);
    if (user != null) request.session(sessions.get(user));
    return JsonPath.read(
        mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$");
  }

  /** The seats (seat numbers) marked anointed in GET /game/players. */
  private List<Object> anointedSeats(String user, String publicId) throws Exception {
    return seatsJson(user, publicId).stream()
        .filter(seat -> Boolean.TRUE.equals(seat.get("anointed")))
        .map(seat -> seat.get("seat"))
        .toList();
  }

  /**
   * The anointing game (6 seats, master not seated): seat 1 wolf, seat 2 farmer, seat 3 spreader, seats 4..6 farmers.
   * Night 1: the spreader anoints seat 2, the wolf mauls seat 4.
   */
  private String anointingGame() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 4");
    fixRoles(game, Role.WOLF, Role.FARMER, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    step(game, actions(act(s.get(2), "PLAGUE", s.get(1)), act(s.get(0), "MAUL", s.get(3))))
        .andExpect(status().isOk());
    return game;
  }

  // 14 (rule 56): the anointing of a closed night is public, without its spreader; the spreader sees himself
  @Test
  void anointingOfAClosedNightIsPublicWithoutTheSpreader() throws Exception {
    String game = anointingGame();
    List<String> s = table(game);
    String anointed = s.get(1);
    String spreader = s.get(2);

    // anonymous and a farmer: exactly the anointing, no actor, no target secrets; the maul stays hidden
    for (String user : java.util.Arrays.asList(null, s.get(4))) {
      assertThat(inPhase(rows(user, game), "NIGHT")).singleElement().satisfies(row -> {
        assertThat(row.get("type")).isEqualTo("PLAGUE");
        assertThat(row.get("actor")).isNull();
        assertThat((List<?>) row.get("actors")).isEmpty();
        assertThat(row.get("target")).isEqualTo(anointed);
        assertThat(row.get("blocked")).isNull();
      });
    }

    // the spreader sees his own anointing with himself as actor
    assertThat(ofType(inPhase(rows(spreader, game), "NIGHT"), "PLAGUE")).singleElement()
        .satisfies(row -> assertThat(row.get("actor")).isEqualTo(spreader));

    assertThat(anointedSeats(null, game)).containsExactly(2);
    assertThat(anointedSeats(s.get(4), game)).containsExactly(2);
  }

  // 15 (rule 10): the day plague kills the anointed; the anointing passes to the nearest living seats on both sides
  @Test
  void anointingPassesToTheNeighboursOfTheDeadAnointed() throws Exception {
    String game = create(7, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 5");
    fixRoles(game, Role.WOLF, Role.FARMER, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    // night 1: the spreader (seat 3) anoints seat 4, the wolf mauls seat 7
    step(game, actions(act(s.get(2), "PLAGUE", s.get(3)), act(s.get(0), "MAUL", s.get(6))))
        .andExpect(status().isOk());
    // day 1, VOTE: the plague kills the anointed seat 4
    step(game, actions(act(s.get(2), "PLAGUE", s.get(3)))).andExpect(status().isOk());

    assertThat(state(game).getEndedAt()).isNull();
    // seat 4 is dead, not anointed; seats 3 and 5 are the nearest living seats on both sides
    assertThat(anointedSeats(null, game)).containsExactly(3, 5);
    assertThat(seatsJson(null, game).get(3)).containsEntry("dead", true).containsEntry("anointed", false);
  }

  // 16 (rule 53): a blocked anointing anoints nobody and is not published
  @Test
  void blockedAnointingIsNotPublic() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"ILLUSIONIST\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 2");
    fixRoles(game, Role.WOLF, Role.ILLUSIONIST, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String spreader = s.get(2);
    // the illusionist blocks the spreader the same night: his anointing is blocked
    step(game, actions(act(s.get(1), "BLOCK", spreader), act(spreader, "PLAGUE", s.get(3)), act(s.get(0), "MAUL", s.get(4))))
        .andExpect(status().isOk());

    // the master sees the blocked anointing; anonymous and a farmer see no night row at all
    assertThat(ofType(inPhase(rows(MASTER, game), "NIGHT"), "PLAGUE")).singleElement()
        .satisfies(row -> assertThat(row.get("blocked")).isEqualTo(true));
    for (String user : java.util.Arrays.asList(null, s.get(3))) {
      assertThat(inPhase(rows(user, game), "NIGHT")).as(String.valueOf(user)).isEmpty();
    }
    assertThat(anointedSeats(null, game)).isEmpty();
  }
}
