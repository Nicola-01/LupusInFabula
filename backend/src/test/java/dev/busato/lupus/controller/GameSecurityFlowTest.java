package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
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
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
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
 * Who may call what: anonymous callers get 401, only the master may send actions and commands (403 for
 * everybody else), unknown games give 404 and POSTs without the CSRF token give 403. Each test runs in a
 * transaction rolled back at the end. Usernames use the prefix "c4-" to avoid clashes with other tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameSecurityFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "c4-master";
  private static final String MASTER2 = "c4-master2";
  private static final String OUT = "c4-out";
  private static final String[] PLAYERS = {
    "c4-p1", "c4-p2", "c4-p3", "c4-p4", "c4-p5", "c4-p6", "c4-p7", "c4-p8", "c4-p9", "c4-p10"
  };
  // five seats: a seer, a wolf, three farmers
  private static final String FIVE =
      "{\"players\": [\"c4-p1\", \"c4-p2\", \"c4-p3\", \"c4-p4\", \"c4-p5\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}";
  // the second table of test 4 and 6: other five players
  private static final String FIVE_OTHER =
      "{\"players\": [\"c4-p6\", \"c4-p7\", \"c4-p8\", \"c4-p9\", \"c4-p10\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    signup(MASTER2);
    for (String name : PLAYERS) signup(name);
    signup(OUT);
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

  /** The user creates a game from the body; returns its publicId. */
  private String create(String user, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(user))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    // as in production: the following reads come from the database
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** POST /game/actions/{publicId} as the given user. */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** POST /game/status/{publicId} END_GAME as the given user. */
  private ResultActions endGame(String user, String publicId) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"END_GAME\"}"));
  }

  /** GET /game/status/{publicId} as the given user. */
  private ResultActions getStatus(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/status/" + publicId).session(sessions.get(user)));
  }

  private Game state(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(state(publicId));
  }

  private List<GameAction> log(String publicId) {
    return gameActionRepository.findLog(state(publicId));
  }

  private String userWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .findFirst()
        .orElseThrow()
        .getPlayer()
        .getUsername();
  }

  /** The farmers' usernames in seat order. */
  private List<String> farmers(String publicId) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == Role.FARMER)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  private boolean noneDead(String publicId) {
    return seats(publicId).stream().allMatch(seat -> seat.getDeathRound() == null);
  }

  /** The seer looks at the wolf, the wolf mauls the first farmer. */
  private String nightBody(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    return ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(userWithRole(publicId, Role.SEER), wolf, wolf, farmers(publicId).get(0));
  }

  /** A body with votes, given as pairs of usernames: voter1, target1, voter2, target2, ... */
  private static String votes(String... pairs) {
    List<String> items = new ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2) {
      items.add("{\"voter\": \"%s\", \"target\": \"%s\"}".formatted(pairs[i], pairs[i + 1]));
    }
    return "{\"votes\": [" + String.join(", ", items) + "]}";
  }

  /** The four read-only views are public: no session, and the game is still answered. */
  @Test
  void publicReadOnlyViewsAreOpenToAnonymous() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc.perform(get("/game/status/" + game)).andExpect(status().isOk())
        .andExpect(jsonPath("$.publicId").value(game));
    mockMvc.perform(get("/game/players/" + game)).andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(5)));
    mockMvc.perform(get("/game/configuration/" + game)).andExpect(status().isOk());
    mockMvc.perform(get("/game/live")).andExpect(status().isOk());
    mockMvc.perform(get("/game/status/nope")).andExpect(status().isNotFound());
  }

  @Test
  void anonymousCannotCommandOrPlayOrReadActions() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc
        .perform(post("/game/status/" + game).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(get("/game/actions/" + game)).andExpect(status().isUnauthorized());
    assertThat(state(game).getEndedAt()).isNull();
  }

  @Test
  void anonymousGets401() throws Exception {
    mockMvc.perform(get("/game/list")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/game/actions/x")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/village/x")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(post("/game/create").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(FIVE))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(post("/game/actions/x").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(post("/game/status/x").with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void playerOfTheGameGets403OnMasterUrls() throws Exception {
    String game = create(MASTER, FIVE);
    String player = "c4-p1";

    mockMvc.perform(get("/game/actions/" + game).session(sessions.get(player)))
        .andExpect(status().isForbidden());
    play(player, game, nightBody(game)).andExpect(status().isForbidden());
    endGame(player, game).andExpect(status().isForbidden());

    getStatus(MASTER, game)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("NIGHT"));
    assertThat(state(game).getSubphase().name()).isEqualTo("NIGHT");
  }

  @Test
  void outsiderGets403() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc.perform(get("/game/actions/" + game).session(sessions.get(OUT)))
        .andExpect(status().isForbidden());
    play(OUT, game, nightBody(game)).andExpect(status().isForbidden());
    endGame(OUT, game).andExpect(status().isForbidden());

    getStatus(OUT, game).andExpect(status().isOk());
  }

  @Test
  void masterOfAnotherGameGets403() throws Exception {
    String gameA = create(MASTER, FIVE);
    String gameB = create(MASTER2, FIVE_OTHER);

    endGame(MASTER2, gameA).andExpect(status().isForbidden());

    play(MASTER, gameA, nightBody(gameA)).andExpect(status().isOk());

    // game B is untouched by the night of A
    getStatus(MASTER2, gameB)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("NIGHT"));
    assertThat(state(gameB).getSubphase().name()).isEqualTo("NIGHT");
    assertThat(noneDead(gameB)).isTrue();
    assertThat(log(gameB)).isEmpty();

    endGame(MASTER2, gameB).andExpect(status().isOk());
    getStatus(MASTER, gameA).andExpect(jsonPath("$.endedAt", nullValue()));
  }

  @Test
  void unknownGameIs404() throws Exception {
    mockMvc.perform(get("/game/status/nope").session(sessions.get(MASTER)))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/game/players/nope").session(sessions.get(MASTER)))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/game/configuration/nope").session(sessions.get(MASTER)))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/game/actions/nope").session(sessions.get(MASTER)))
        .andExpect(status().isNotFound());
    play(MASTER, "nope", "{}").andExpect(status().isNotFound());
    endGame(MASTER, "nope").andExpect(status().isNotFound());
  }

  @Test
  void postWithoutCsrfIs403() throws Exception {
    long gamesBefore = gameRepository.count();
    String game = create(MASTER, FIVE);
    String night = nightBody(game);

    mockMvc
        .perform(post("/game/status/" + game).session(sessions.get(MASTER))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isForbidden());
    getStatus(MASTER, game).andExpect(jsonPath("$.endedAt", nullValue()));

    mockMvc
        .perform(post("/game/actions/" + game).session(sessions.get(MASTER))
            .contentType(MediaType.APPLICATION_JSON).content(night))
        .andExpect(status().isForbidden());
    assertThat(log(game)).isEmpty();

    mockMvc
        .perform(post("/game/create").session(sessions.get(MASTER))
            .contentType(MediaType.APPLICATION_JSON).content(FIVE_OTHER))
        .andExpect(status().isForbidden());
    // only the FIVE game above was saved
    assertThat(gameRepository.count()).isEqualTo(gamesBefore + 1);
  }

  @Test
  void invalidNightIsAllOrNothing() throws Exception {
    String game = create(MASTER, FIVE);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = farmers(game).get(0);
    // the seer investigates himself: invalid, so the maul must not be saved either
    String body = ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(seer, seer, wolf, farmer);

    play(MASTER, game, body).andExpect(status().isBadRequest());

    assertThat(log(game)).isEmpty();
    assertThat(noneDead(game)).isTrue();
    getStatus(MASTER, game)
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.round").value(1));
  }

  @Test
  void duplicateActionsAreBadRequestNot500() throws Exception {
    String game = create(MASTER, FIVE);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = farmers(game).get(0);
    // the same seer action twice, plus the maul
    String seerAction = "{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}".formatted(seer, wolf);
    String body = "{\"actions\": [%s, %s, {\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}"
        .formatted(seerAction, seerAction, wolf, farmer);

    play(MASTER, game, body).andExpect(status().isBadRequest());

    assertThat(log(game)).isEmpty();
    assertThat(noneDead(game)).isTrue();
  }

  @Test
  void extraVoteIsBadRequestNot500() throws Exception {
    String game = create(MASTER, FIVE);
    play(MASTER, game, nightBody(game)).andExpect(status().isOk());
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = farmers(game);
    String dead = farmers.get(0);
    String a = farmers.get(1);
    String b = farmers.get(2);

    // every seat plus the seer voting twice
    play(MASTER, game, votes(seer, wolf, dead, wolf, a, wolf, b, a, wolf, b, seer, wolf))
        .andExpect(status().isBadRequest());
    // the wolf has no vote
    play(MASTER, game, votes(seer, wolf, dead, wolf, a, wolf, b, a))
        .andExpect(status().isBadRequest());
    // a vote for a player who is not in the game
    play(MASTER, game, votes(seer, wolf, dead, wolf, a, wolf, b, a, wolf, OUT))
        .andExpect(status().isBadRequest());

    assertThat(log(game)).noneMatch(action -> action.getType() == ActionType.VOTE);
    getStatus(MASTER, game).andExpect(jsonPath("$.phase").value("DAY"));
  }
}
