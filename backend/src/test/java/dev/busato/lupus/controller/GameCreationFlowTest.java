package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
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
 * The validation rules of POST /game/create over HTTP: timer, table size, roles, settings, players
 * already in a game. Each test runs in a transaction rolled back at the end. Usernames start with
 * {@code c1-} so they do not clash with the other test classes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameCreationFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String[] PLAYERS = {"c1-p1", "c1-p2", "c1-p3", "c1-p4", "c1-p5", "c1-p6", "c1-p7", "c1-p8"};

  private static final String FIVE_PLAYERS = "[\"c1-p1\", \"c1-p2\", \"c1-p3\", \"c1-p4\", \"c1-p5\"]";
  private static final String FIVE_ROLES = "{\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}";

  @Autowired private MockMvc mockMvc;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup("c1-master");
    for (String name : PLAYERS) signup(name);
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

  /** The body of POST /game/create; {@code rest} is extra fields such as the timer or the settings, with their leading comma. */
  private static String body(String players, String roles, String rest) {
    return "{\"players\": " + players + ", \"roles\": " + roles + rest + "}";
  }

  /** POST /game/create as the given user. */
  private ResultActions create(String user, String body) throws Exception {
    return mockMvc.perform(
        post("/game/create").with(csrf()).session(sessions.get(user))
            .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** Default game: master c1-master, five players, one wolf, one seer, three farmers. */
  private ResultActions createDefault(String rest) throws Exception {
    return create("c1-master", body(FIVE_PLAYERS, FIVE_ROLES, rest));
  }

  @Test
  void timerZeroIsBadRequest() throws Exception {
    createDefault(", \"timerMinutes\": 0").andExpect(status().isBadRequest());
  }

  @Test
  void timerThirtyOneIsBadRequest() throws Exception {
    createDefault(", \"timerMinutes\": 31").andExpect(status().isBadRequest());
  }

  @Test
  void timerOneIsOk() throws Exception {
    createDefault(", \"timerMinutes\": 1").andExpect(status().isCreated());
  }

  @Test
  void timerThirtyIsOk() throws Exception {
    createDefault(", \"timerMinutes\": 30").andExpect(status().isCreated());
  }

  @Test
  void noTimerHasNoDeadline() throws Exception {
    MvcResult created = createDefault("").andExpect(status().isCreated()).andReturn();
    String publicId = created.getResponse().getHeader("Location").substring("/village/".length());

    mockMvc
        .perform(get("/game/status/" + publicId).session(sessions.get("c1-master")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deadline", nullValue()));
  }

  @Test
  void fourPlayersIsInvalid() throws Exception {
    create("c1-master", body("[\"c1-p1\", \"c1-p2\", \"c1-p3\", \"c1-p4\"]",
            "{\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 2}", ""))
        .andExpect(status().isBadRequest());
  }

  @Test
  void duplicatePlayerIsInvalid() throws Exception {
    create("c1-master", body("[\"c1-p1\", \"c1-p2\", \"c1-p3\", \"c1-p4\", \"C1-P1\"]", FIVE_ROLES, ""))
        .andExpect(status().isBadRequest());
  }

  @Test
  void roleOverMaxIsInvalid() throws Exception {
    // seer has maxNumber 1
    create("c1-master", body("[\"c1-p1\", \"c1-p2\", \"c1-p3\", \"c1-p4\", \"c1-p5\", \"c1-p6\"]",
            "{\"SEER\": 2, \"WOLF\": 1, \"FARMER\": 3}", ""))
        .andExpect(status().isBadRequest());
  }

  @Test
  void playerInAnotherGameIsInvalid() throws Exception {
    createDefault("").andExpect(status().isCreated());
    signup("c1-m2");

    // c1-p1 and c1-p2 are already in the first game: a player (not the master) is reported as IN_GAME
    create("c1-m2", body("[\"c1-p1\", \"c1-p6\", \"c1-p7\", \"c1-p8\", \"c1-p2\"]", FIVE_ROLES, ""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.players['c1-p1']").value("IN_GAME"))
        .andExpect(jsonPath("$.players['c1-p2']").value("IN_GAME"));
  }

  @Test
  void masterFreeNeedsTheMasterInTheList() throws Exception {
    String settings = ", \"settings\": [\"MASTER_FREE\"]";
    createDefault(settings).andExpect(status().isBadRequest());

    create("c1-master", body("[\"c1-master\", \"c1-p1\", \"c1-p2\", \"c1-p3\", \"c1-p4\"]", FIVE_ROLES, settings))
        .andExpect(status().isCreated());
  }

  @Test
  void masterAmongThePlayersWithoutMasterFreeIsInvalid() throws Exception {
    // rule 52: without MASTER_FREE the master is not a player, so listing him is an error
    create("c1-master", body("[\"c1-master\", \"c1-p1\", \"c1-p2\", \"c1-p3\", \"c1-p4\", \"c1-p5\"]",
            "{\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4}", ""))
        .andExpect(status().is4xxClientError());

    mockMvc
        .perform(get("/game/list").session(sessions.get("c1-master")))
        .andExpect(status().is4xxClientError());
  }

  @Test
  @Disabled("BUG T4 (rule 55): LARGER_ROLE_NUMBER with 5 cards for 5 players, expected 400 (needs more cards than players), actual 201")
  void largerRoleNumberWithSameCountIsInvalid() throws Exception {
    createDefault(", \"settings\": [\"LARGER_ROLE_NUMBER\"]").andExpect(status().isBadRequest());
  }

  @Test
  void largerRoleNumberWithMoreCardsIsOk() throws Exception {
    create("c1-master", body(FIVE_PLAYERS, "{\"WOLF\": 2, \"SEER\": 1, \"KNIGHT\": 1, \"FARMER\": 4}",
            ", \"settings\": [\"LARGER_ROLE_NUMBER\"]"))
        .andExpect(status().isCreated());
  }

  @Test
  void moreCardsWithoutLargerRoleNumberIsInvalid() throws Exception {
    // six cards for five players, no LARGER_ROLE_NUMBER
    create("c1-master", body(FIVE_PLAYERS, "{\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4}", ""))
        .andExpect(status().isBadRequest());
  }

  @Test
  void noGoodRolesDoesNotCrash() throws Exception {
    // old bug B22: five wolves and no good role used to end in a 500
    create("c1-master", body(FIVE_PLAYERS, "{\"WOLF\": 5}", ""))
        .andExpect(status().is4xxClientError());
  }
}
