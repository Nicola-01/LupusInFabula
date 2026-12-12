package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * The public logs and statistics of a user (expected-behavior.md section 8): GET /user/{username}/logs and
 * GET /user/{username}/statistic. Only ended games count; the games run as master do not appear in the logs
 * but count as "mastered" (except MASTER_FREE). Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserStatisticFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "ust-master";

  /** Master games: five seats ust-p1..ust-p5 (the master is not seated). */
  private static final Map<String, Role> FIRST_ROLES =
      Map.of("ust-p1", Role.WOLF, "ust-p2", Role.SEER, "ust-p3", Role.FARMER, "ust-p4", Role.FARMER, "ust-p5", Role.FARMER);
  /** The second game: ust-p1 is a seer, ust-p2 a wolf, the farmers stay farmers. */
  private static final Map<String, Role> SECOND_ROLES =
      Map.of("ust-p1", Role.SEER, "ust-p2", Role.WOLF, "ust-p3", Role.FARMER, "ust-p4", Role.FARMER, "ust-p5", Role.FARMER);

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= 6; i++) signup("ust-p" + i);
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

  /** A game with a master and the seats ust-p1..ust-p5; returns its publicId. */
  private String createMasterGame() throws Exception {
    String names = IntStream.rangeClosed(1, 5).mapToObj(i -> "\"ust-p" + i + "\"").collect(Collectors.joining(", "));
    return create("{\"players\": [" + names + "], \"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}");
  }

  /** A MASTER_FREE game: the creator ust-master has a seat, with ust-p1..ust-p6; returns its publicId. */
  private String createMasterFreeGame() throws Exception {
    String names = IntStream.rangeClosed(1, 6).mapToObj(i -> "\"ust-p" + i + "\"").collect(Collectors.joining(", "));
    return create("{\"players\": [\"ust-master\", " + names + "], \"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5}, "
        + "\"settings\": [\"MASTER_FREE\"]}");
  }

  /** Sets the role of every seat by username: the roles are dealt at random, so the test fixes them. */
  private void setRoles(String publicId, Map<String, Role> byUser) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(byUser.get(gp.getPlayer().getUsername()));
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  private Game state(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(state(publicId));
  }

  /** The usernames in seat order. */
  private List<String> table(String publicId) {
    return seats(publicId).stream()
        .sorted((a, b) -> Integer.compare(a.getSeat(), b.getSeat()))
        .map(gp -> gp.getPlayer().getUsername())
        .toList();
  }

  /** POST /game/actions/{publicId} as the master (the master plays the night). */
  private ResultActions step(String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(MASTER))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** POST /game/status/{publicId} as the given user, with the command. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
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
    for (String voter : table(publicId)) {
      pairs.add(voter);
      pairs.add(except.getOrDefault(voter, target));
    }
    return votes(pairs.toArray(String[]::new));
  }

  /**
   * A game with a master where the farmers win (as in StakeEdgeFlowTest, stake in ballot 1): the seer looks at
   * the wolf, the wolf mauls ust-p3, everyone votes the wolf, ballot 1 burns the wolf. Returns its publicId.
   */
  private String farmersWin() throws Exception {
    String game = createMasterGame();
    setRoles(game, FIRST_ROLES);
    step(game, actions(action("ust-p2", "INVESTIGATE", "ust-p1"), action("ust-p1", "MAUL", "ust-p3")))
        .andExpect(status().isOk());
    step(game, voteAll(game, "ust-p1", "ust-p1", "ust-p4")).andExpect(status().isOk());
    step(game, votes("ust-p2", "ust-p1", "ust-p5", "ust-p1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("FARMERS"));
    return game;
  }

  private ResultActions logs(String username) throws Exception {
    return mockMvc.perform(get("/user/" + username + "/logs"));
  }

  private ResultActions statistic(String username) throws Exception {
    return mockMvc.perform(get("/user/" + username + "/statistic"));
  }

  @Test
  void unknownUserAndDeletedAccountAreNotFound() throws Exception {
    logs("ust-nobody").andExpect(status().isNotFound());
    statistic("ust-nobody").andExpect(status().isNotFound());

    signup("ust-gone");
    mockMvc
        .perform(delete("/user/me").with(csrf()).session(sessions.get("ust-gone"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"currentPassword\": \"%s\"}".formatted(PASSWORD)))
        .andExpect(status().isNoContent());
    logs("ust-gone").andExpect(status().isNotFound());
    statistic("ust-gone").andExpect(status().isNotFound());
  }

  @Test
  void anonymousCallerSeesTheLogsAndTheStatistic() throws Exception {
    String game = farmersWin();

    // no session at all: the endpoints are public
    logs("ust-p3").andExpect(status().isOk()).andExpect(jsonPath("$[0].publicId").value(game));
    statistic("ust-p3").andExpect(status().isOk()).andExpect(jsonPath("$.roles[0].played").value(1));
  }

  @Test
  void usernameIsCaseInsensitive() throws Exception {
    farmersWin();

    String lower = logs("ust-p1").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    String upper = logs("UST-P1").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(upper).isEqualTo(lower);
    assertThat(lower).contains("\"role\":\"WOLF\"");
  }

  @Test
  void gameInProgressDoesNotAppear() throws Exception {
    String game = createMasterGame();
    setRoles(game, FIRST_ROLES);

    logs("ust-p1").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    statistic("ust-p1")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mastered").value(0))
        .andExpect(jsonPath("$.roles", empty()));
  }

  @Test
  void endedGameAppearsWithItsFields() throws Exception {
    String game = farmersWin();
    int rounds = state(game).getRound();
    int players = seats(game).size();

    // the wolf lost: the wolves are not the winners
    logs("ust-p1")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].publicId").value(game))
        .andExpect(jsonPath("$[0].role").value("WOLF"))
        .andExpect(jsonPath("$[0].faction").value("WOLVES"))
        .andExpect(jsonPath("$[0].winner").value("FARMERS"))
        .andExpect(jsonPath("$[0].won").value(false))
        .andExpect(jsonPath("$[0].rounds").value(rounds))
        .andExpect(jsonPath("$[0].players").value(players))
        .andExpect(jsonPath("$[0].startedAt").value(notNullValue()))
        .andExpect(jsonPath("$[0].endedAt").value(notNullValue()));

    // a farmer and the seer won with the farmers
    logs("ust-p3")
        .andExpect(jsonPath("$[0].role").value("FARMER"))
        .andExpect(jsonPath("$[0].faction").value("FARMERS"))
        .andExpect(jsonPath("$[0].won").value(true));
    logs("ust-p2")
        .andExpect(jsonPath("$[0].role").value("SEER"))
        .andExpect(jsonPath("$[0].won").value(true));
  }

  @Test
  void drawIsNeverAWin() throws Exception {
    String game = createMasterGame();
    setRoles(game, FIRST_ROLES);
    command(MASTER, game, "END_GAME").andExpect(status().isOk()).andExpect(jsonPath("$.winner").value("DRAW"));

    logs("ust-p1")
        .andExpect(jsonPath("$[0].winner").value("DRAW"))
        .andExpect(jsonPath("$[0].won").value(false));
    logs("ust-p3")
        .andExpect(jsonPath("$[0].faction").value("FARMERS"))
        .andExpect(jsonPath("$[0].won").value(false));
  }

  @Test
  void mostRecentGameFirst() throws Exception {
    String first = createMasterGame();
    setRoles(first, FIRST_ROLES);
    command(MASTER, first, "END_GAME").andExpect(status().isOk());

    String second = createMasterGame();
    setRoles(second, FIRST_ROLES);
    command(MASTER, second, "END_GAME").andExpect(status().isOk());

    logs("ust-p1")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(2)))
        .andExpect(jsonPath("$[0].publicId").value(second))
        .andExpect(jsonPath("$[1].publicId").value(first));
  }

  @Test
  void gamesRunAsMasterAreNotInLogsButCountAsMastered() throws Exception {
    String game = createMasterGame();
    setRoles(game, FIRST_ROLES);

    // in progress: nothing yet
    statistic(MASTER).andExpect(status().isOk()).andExpect(jsonPath("$.mastered").value(0));

    command(MASTER, game, "END_GAME").andExpect(status().isOk());

    logs(MASTER).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    statistic(MASTER)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mastered").value(1))
        .andExpect(jsonPath("$.roles", empty()));
  }

  @Test
  void masterFreeGameAppearsInTheCreatorsLogsNotAsMastered() throws Exception {
    String game = createMasterFreeGame();
    setRoles(game, Map.of(
        "ust-master", Role.FARMER, "ust-p1", Role.WOLF, "ust-p2", Role.SEER,
        "ust-p3", Role.FARMER, "ust-p4", Role.FARMER, "ust-p5", Role.FARMER, "ust-p6", Role.FARMER));
    command(MASTER, game, "END_GAME").andExpect(status().isOk());

    logs(MASTER)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].publicId").value(game))
        .andExpect(jsonPath("$[0].role").value("FARMER"))
        .andExpect(jsonPath("$[0].won").value(false));
    statistic(MASTER)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mastered").value(0))
        .andExpect(jsonPath("$.roles", hasSize(1)))
        .andExpect(jsonPath("$.roles[0].role").value("FARMER"))
        .andExpect(jsonPath("$.roles[0].faction").value("FARMERS"))
        .andExpect(jsonPath("$.roles[0].played").value(1))
        .andExpect(jsonPath("$.roles[0].wins").value(0));
  }

  @Test
  void userWithNoGamesHasAnEmptyStatistic() throws Exception {
    signup("ust-idle");

    logs("ust-idle").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
    statistic("ust-idle")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.mastered").value(0))
        .andExpect(jsonPath("$.roles", empty()));
  }

  @Test
  void rolesCountPlayedAndWinsInEnumOrder() throws Exception {
    // game 1: ust-p1 is the wolf (lost), ust-p3 a farmer (won)
    farmersWin();
    // game 2: a draw, ust-p1 is the seer, ust-p2 the wolf, ust-p3 a farmer again
    String second = createMasterGame();
    setRoles(second, SECOND_ROLES);
    command(MASTER, second, "END_GAME").andExpect(status().isOk());

    // ust-p3: FARMER twice, one win and one draw
    statistic("ust-p3")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.roles", hasSize(1)))
        .andExpect(jsonPath("$.roles[0].role").value("FARMER"))
        .andExpect(jsonPath("$.roles[0].faction").value("FARMERS"))
        .andExpect(jsonPath("$.roles[0].played").value(2))
        .andExpect(jsonPath("$.roles[0].wins").value(1));

    // ust-p1: WOLF (game 1) and SEER (game 2), both lost; the rows follow the Role enum order (SEER before WOLF)
    statistic("ust-p1")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.roles", hasSize(2)))
        .andExpect(jsonPath("$.roles[0].role").value("SEER"))
        .andExpect(jsonPath("$.roles[0].played").value(1))
        .andExpect(jsonPath("$.roles[0].wins").value(0))
        .andExpect(jsonPath("$.roles[1].role").value("WOLF"))
        .andExpect(jsonPath("$.roles[1].faction").value("WOLVES"))
        .andExpect(jsonPath("$.roles[1].played").value(1))
        .andExpect(jsonPath("$.roles[1].wins").value(0));
  }
}
