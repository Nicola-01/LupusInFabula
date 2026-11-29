package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.everyItem;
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
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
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
 * Reading a game without an account (expected behaviour section 1). Anonymous callers (no session at all)
 * read the public views, get 401 on everything protected, see no role while the game runs and every role
 * once it has ended. A logged-out user who does not play sees the same as an anonymous one. Each test runs
 * in a transaction rolled back at the end. Usernames use the prefix "an-" to avoid clashes with other tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AnonymousViewFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "an-master";
  private static final String OUT = "an-out";
  private static final String[] PLAYERS = {"an-p1", "an-p2", "an-p3", "an-p4", "an-p5"};
  // five seats: a seer, a wolf, three farmers
  private static final String FIVE =
      "{\"players\": [\"an-p1\", \"an-p2\", \"an-p3\", \"an-p4\", \"an-p5\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}";
  private static final String FIVE_TIMED =
      "{\"players\": [\"an-p1\", \"an-p2\", \"an-p3\", \"an-p4\", \"an-p5\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}, \"timerMinutes\": 5}";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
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

  private Game state(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(state(publicId));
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

  /** The seer looks at the wolf, the wolf mauls the first farmer. */
  private String nightBody(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    return ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(userWithRole(publicId, Role.SEER), wolf, wolf, farmers(publicId).get(0));
  }

  /** The body of GET /game/players/{publicId} as an anonymous caller (no session). */
  private String anonymousPlayersBody(String publicId) throws Exception {
    return mockMvc.perform(get("/game/players/" + publicId)).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
  }

  @Test
  void publicGetsAre200ForAnonymous() throws Exception {
    String game = create(MASTER, FIVE_TIMED);

    mockMvc.perform(get("/game/status/" + game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.timerMinutes").value(5))
        .andExpect(jsonPath("$.deadline", notNullValue()));
    mockMvc.perform(get("/game/players/" + game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(5)));
    mockMvc.perform(get("/game/configuration/" + game)).andExpect(status().isOk());
    mockMvc.perform(get("/game/live"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[*].publicId", hasItem(game)));
  }

  @Test
  void protectedUrlsAre401ForAnonymous() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc
        .perform(post("/game/status/" + game).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isUnauthorized());
    assertThat(state(game).getEndedAt()).isNull();

    mockMvc
        .perform(post("/game/actions/" + game).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isUnauthorized());
    mockMvc
        .perform(post("/game/create").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(FIVE))
        .andExpect(status().isUnauthorized());
    mockMvc.perform(get("/game/actions/" + game)).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/game/settings")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/game/list")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/user/me")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/session")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/village/" + game)).andExpect(status().isUnauthorized());
  }

  // the CSRF filter runs before the login check: an anonymous POST without token is refused with 403 (user decision)
  @Test
  void anonymousPostWithoutCsrfIs403() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc
        .perform(post("/game/status/" + game).contentType(MediaType.APPLICATION_JSON)
            .content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isForbidden());
    assertThat(state(game).getEndedAt()).isNull();
  }

  @Test
  void anonymousSeesNoRoleDuringTheGame() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc.perform(get("/game/players/" + game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(5)))
        .andExpect(jsonPath("$[*].role", everyItem(nullValue())));

    play(MASTER, game, nightBody(game)).andExpect(status().isOk());
    String dead = farmers(game).get(0);

    mockMvc.perform(get("/game/players/" + game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.username=='%s')].dead".formatted(dead), hasItem(true)))
        .andExpect(jsonPath("$[*].role", everyItem(nullValue())));
  }

  @Test
  void anonymousSeesEveryRoleWhenTheGameEnded() throws Exception {
    String game = create(MASTER, FIVE);

    endGame(MASTER, game).andExpect(status().isOk());

    MvcResult result =
        mockMvc.perform(get("/game/players/" + game)).andExpect(status().isOk()).andReturn();
    List<String> roles =
        JsonPath.read(result.getResponse().getContentAsString(), "$[*].role");
    assertThat(roles).allMatch(role -> role != null);
    assertThat(roles.stream().filter("WOLF"::equals).count()).isEqualTo(1);
    assertThat(roles.stream().filter("SEER"::equals).count()).isEqualTo(1);
    assertThat(roles.stream().filter("FARMER"::equals).count()).isEqualTo(3);
  }

  @Test
  void unknownGameIs404ForAnonymous() throws Exception {
    mockMvc.perform(get("/game/status/nope")).andExpect(status().isNotFound());
    mockMvc.perform(get("/game/players/nope")).andExpect(status().isNotFound());
    mockMvc.perform(get("/game/configuration/nope")).andExpect(status().isNotFound());
  }

  @Test
  void loggedOutsiderSeesTheSameAsAnonymous() throws Exception {
    String game = create(MASTER, FIVE);
    play(MASTER, game, nightBody(game)).andExpect(status().isOk());

    String anonymousPlayers = anonymousPlayersBody(game);
    String outsiderPlayers =
        mockMvc.perform(get("/game/players/" + game).session(sessions.get(OUT)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(outsiderPlayers).isEqualTo(anonymousPlayers);

    String anonymousStatus =
        mockMvc.perform(get("/game/status/" + game)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
    String outsiderStatus =
        mockMvc.perform(get("/game/status/" + game).session(sessions.get(OUT)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(outsiderStatus).isEqualTo(anonymousStatus);
  }

  // GET /game/insights needs a login: an anonymous request is refused, also after the end (user decision)
  @Test
  void anonymousInsightsAre401EvenAfterTheEnd() throws Exception {
    String game = create(MASTER, FIVE);

    mockMvc.perform(get("/game/insights/" + game)).andExpect(status().isUnauthorized());

    endGame(MASTER, game).andExpect(status().isOk());

    mockMvc.perform(get("/game/insights/" + game)).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/game/insights/nope")).andExpect(status().isUnauthorized());
  }
}
