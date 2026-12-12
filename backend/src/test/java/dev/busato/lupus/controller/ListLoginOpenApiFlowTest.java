package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * GET /game/list over HTTP (the games of the caller, 50 at most), POST /login without keepLogged, and
 * the OpenAPI spec at /v3/api-docs (docs/expected-behavior.md section 11). Each test runs in a
 * transaction rolled back at the end. Usernames start with {@code llo-}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListLoginOpenApiFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String[] PLAYERS = {"llo-p1", "llo-p2", "llo-p3", "llo-p4", "llo-p5"};

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper mapper;
  @Autowired private GameRepository gameRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private JdbcTemplate jdbcTemplate;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    for (String name : List.of("llo-u", "llo-m", "llo-x")) signup(name);
    for (int i = 1; i <= 14; i++) signup("llo-p" + i);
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

  /** POST /game/create as {@code master}; {@code settings} is "" or ", \"settings\": [...]" with its comma. */
  private String create(String master, String settings, String... players) throws Exception {
    StringBuilder names = new StringBuilder();
    for (String p : players) names.append(names.isEmpty() ? "" : ", ").append('"').append(p).append('"');
    String roles = "{\"WOLF\": 1, \"SEER\": 1, \"FARMER\": %d}".formatted(players.length - 2);
    String body = "{\"players\": [%s], \"roles\": %s%s}".formatted(names, roles, settings);
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(master))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** A game with a master outside the list: the players are the given ones (five). */
  private String game(String master, String... players) throws Exception {
    return create(master, "", players);
  }

  /** A MASTER_FREE game: the master is in the list too (seven seats). */
  private String masterFree(String master, String... players) throws Exception {
    return create(master, ", \"settings\": [\"MASTER_FREE\"]", players);
  }

  /** POST /game/status with END_GAME as the given user. */
  private void endGame(String user, String publicId) throws Exception {
    mockMvc
        .perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isOk());
  }

  /** The body of GET /game/list as the given user, parsed into rows. */
  private List<Map<String, Object>> list(String user) throws Exception {
    String json =
        mockMvc
            .perform(get("/game/list").session(sessions.get(user)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(json, "$");
  }

  private static List<Object> ids(List<Map<String, Object>> rows) {
    return rows.stream().map(r -> r.get("publicId")).collect(Collectors.toList());
  }

  private static Map<String, Object> rowOf(List<Map<String, Object>> rows, String publicId) {
    return rows.stream().filter(r -> publicId.equals(r.get("publicId"))).findFirst().orElseThrow();
  }

  /** Sets the start of a game straight in the database (the entity field is not updatable). */
  private void setStartedAt(String publicId, Instant when) {
    jdbcTemplate.update(
        "UPDATE game SET started_at = ? WHERE public_id = ?", Timestamp.from(when), publicId);
  }

  private void flushAndClear() {
    gameRepository.flush();
    entityManager.clear();
  }

  private ResultActions login(String body) throws Exception {
    return mockMvc.perform(
        post("/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
  }

  // ---------------------------------------------------------------- GET /game/list

  @Test
  void list_anonymous_isUnauthorized() throws Exception {
    mockMvc.perform(get("/game/list")).andExpect(status().isUnauthorized());
  }

  @Test
  void list_withNoGames_isAnEmptyArray() throws Exception {
    mockMvc
        .perform(get("/game/list").session(sessions.get("llo-u")))
        .andExpect(status().isOk())
        .andExpect(content().string("[]"));
  }

  @Test
  void list_showsTheGamesOfMasterAndOfSeatedPlayer_notOthers() throws Exception {
    // one open game per user (as master or player): the seated game is ended before U makes his own
    String seatedIn = game("llo-m", "llo-u", "llo-p6", "llo-p7", "llo-p8", "llo-p9");
    endGame("llo-m", seatedIn);
    String masterOf = game("llo-u", PLAYERS);
    String others = game("llo-x", "llo-p10", "llo-p11", "llo-p12", "llo-p13", "llo-p14");

    List<Map<String, Object>> rows = list("llo-u");

    assertThat(ids(rows)).hasSize(2).containsExactlyInAnyOrder(masterOf, seatedIn).doesNotContain(others);
    assertThat(rowOf(rows, masterOf).get("master")).isEqualTo(true);
    assertThat(rowOf(rows, seatedIn).get("master")).isEqualTo(false);
    for (Map<String, Object> row : rows) {
      assertThat(row).containsKeys("publicId", "startedAt", "endedAt", "winner", "master");
    }
  }

  @Test
  void list_endedGame_hasEndedAtAndWinner_openGame_hasNoEndedAt() throws Exception {
    // one open game per user: U's game as master is ended before he sits in the open one
    String ended = game("llo-u", PLAYERS);
    endGame("llo-u", ended);
    String open = game("llo-m", "llo-u", "llo-p6", "llo-p7", "llo-p8", "llo-p9");

    List<Map<String, Object>> rows = list("llo-u");

    Map<String, Object> endedRow = rowOf(rows, ended);
    assertThat(endedRow.get("endedAt")).isNotNull();
    assertThat(endedRow.get("winner")).isNotNull();
    Map<String, Object> openRow = rowOf(rows, open);
    assertThat(openRow.get("endedAt")).isNull();
    assertThat(openRow.get("winner")).isNull();
  }

  @Test
  void list_masterFreeGameCreatedByTheUser_saysMasterTrue() throws Exception {
    String game = masterFree("llo-u", "llo-u", "llo-p1", "llo-p2", "llo-p3", "llo-p4", "llo-p5", "llo-p6");

    assertThat(rowOf(list("llo-u"), game).get("master")).isEqualTo(true);
  }

  @Test
  void list_isOrderedByStartedAtDescending() throws Exception {
    String first = game("llo-u", PLAYERS);
    endGame("llo-u", first);
    String second = game("llo-u", PLAYERS);
    endGame("llo-u", second);
    String third = game("llo-u", PLAYERS);
    endGame("llo-u", third);

    // not created in this order: the oldest is "first" at -3h, "third" at -2h, "second" at -1h
    Instant now = Instant.now();
    setStartedAt(first, now.minus(Duration.ofHours(3)));
    setStartedAt(second, now.minus(Duration.ofHours(1)));
    setStartedAt(third, now.minus(Duration.ofHours(2)));
    flushAndClear();

    assertThat(ids(list("llo-u"))).containsExactly(second, third, first);
  }

  @Test
  void list_givesAtMost50_andTheOldestIsTheOneLeftOut() throws Exception {
    List<String> created = new ArrayList<>();
    for (int i = 0; i < 51; i++) {
      String id = game("llo-u", PLAYERS);
      endGame("llo-u", id);
      created.add(id);
    }
    Instant base = Instant.now();
    for (int i = 0; i < 51; i++) setStartedAt(created.get(i), base.plusSeconds(i));
    flushAndClear();

    List<Map<String, Object>> rows = list("llo-u");

    // created.get(0) is the oldest; the 50 most recent remain, newest first
    List<Object> expected = new ArrayList<>(created.subList(1, 51));
    Collections.reverse(expected);
    assertThat(ids(rows)).hasSize(50).doesNotContain(created.get(0)).containsExactlyElementsOf(expected);
  }

  // ---------------------------------------------------------------- POST /login

  @Test
  void login_withoutKeepLogged_is204_sessionOnly_noRememberMeCookie() throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"user\": \"llo-u\", \"password\": \"%s\"}".formatted(PASSWORD)))
            .andExpect(status().isNoContent())
            .andExpect(cookie().doesNotExist("remember-me"))
            .andReturn();
    MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
    assertThat(session).isNotNull();

    mockMvc
        .perform(get("/api/session").session(session))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.username").value("llo-u"));
  }

  @Test
  void login_withKeepLoggedNull_behavesLikeOmitted() throws Exception {
    login("{\"user\": \"llo-u\", \"password\": \"%s\", \"keepLogged\": null}".formatted(PASSWORD))
        .andExpect(status().isNoContent())
        .andExpect(cookie().doesNotExist("remember-me"));
  }

  @Test
  void login_wrongPasswordWithoutKeepLogged_isUnauthorized_notBadRequest() throws Exception {
    login("{\"user\": \"llo-u\", \"password\": \"Wrong0pass!\"}")
        .andExpect(status().isUnauthorized());
  }

  // ---------------------------------------------------------------- OpenAPI

  /** The first media type of a response or request body, e.g. application/json. */
  private static Map<String, Object> firstSchema(Map<String, Object> node) {
    Map<String, Object> content = (Map<String, Object>) node.get("content");
    Map<String, Object> media = (Map<String, Object>) content.values().iterator().next();
    return (Map<String, Object>) media.get("schema");
  }

  /** True when the schema admits null: OpenAPI 3.1 type array with "null", or nullable: true. */
  private static boolean admitsNull(Map<String, Object> schema) {
    Object type = schema.get("type");
    if (type instanceof List<?> types && types.contains("null")) return true;
    if (Boolean.TRUE.equals(schema.get("nullable"))) return true;
    for (String key : List.of("anyOf", "oneOf")) {
      Object options = schema.get(key);
      if (options instanceof List<?> list) {
        for (Object option : list) {
          if (option instanceof Map<?, ?> m && admitsNull((Map<String, Object>) m)) return true;
        }
      }
    }
    return false;
  }

  @Test
  void openApi_isPublicJson_withTheDocumentedResponses() throws Exception {
    String json =
        mockMvc
            .perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andReturn()
            .getResponse()
            .getContentAsString();

    // GET /game/list: 200 is an array of GameSummaryResponse
    Map<String, Object> list200 = JsonPath.read(json, "$.paths['/game/list'].get.responses['200']");
    Map<String, Object> listSchema = firstSchema(list200);
    assertThat(listSchema.get("type")).isEqualTo("array");
    assertThat((String) ((Map<String, Object>) listSchema.get("items")).get("$ref"))
        .endsWith("GameSummaryResponse");

    // the status codes of signup, game creation, login and logout
    Map<String, Object> paths = JsonPath.read(json, "$.paths");
    assertThat(paths).containsKey("/logout");
    assertThat(responsesOf(paths, "/signup", "post")).containsKey("201");
    assertThat(responsesOf(paths, "/game/create", "post")).containsKey("201");
    assertThat(responsesOf(paths, "/login", "post")).containsKey("204");

    // every operation has a default response pointing at ProblemDetail
    Set<String> methods = Set.of("get", "post", "put", "patch", "delete");
    for (Map.Entry<String, Object> path : paths.entrySet()) {
      for (Map.Entry<String, Object> op : ((Map<String, Object>) path.getValue()).entrySet()) {
        if (!methods.contains(op.getKey())) continue;
        Map<String, Object> responses = (Map<String, Object>) ((Map<String, Object>) op.getValue()).get("responses");
        Map<String, Object> defaults = (Map<String, Object>) responses.get("default");
        assertThat(defaults).as("default response of %s %s", op.getKey(), path.getKey()).isNotNull();
        String ref = (String) firstSchema(defaults).get("$ref");
        assertThat(ref).as("default response of %s %s", op.getKey(), path.getKey()).endsWith("ProblemDetail");
      }
    }

    // GamePlayerResponse: every property is required, role admits null
    Map<String, Object> gamePlayer = JsonPath.read(json, "$.components.schemas.GamePlayerResponse");
    Map<String, Object> properties = (Map<String, Object>) gamePlayer.get("properties");
    List<String> required = (List<String>) gamePlayer.get("required");
    assertThat(required).containsAll(properties.keySet());
    assertThat(admitsNull((Map<String, Object>) properties.get("role")))
        .as("role schema: %s", properties.get("role"))
        .isTrue();
  }

  private static Map<String, Object> responsesOf(Map<String, Object> paths, String path, String method) {
    Map<String, Object> operation = (Map<String, Object>) ((Map<String, Object>) paths.get(path)).get(method);
    assertThat(operation).as("%s %s", method, path).isNotNull();
    return (Map<String, Object>) operation.get("responses");
  }
}
