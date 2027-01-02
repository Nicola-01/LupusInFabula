package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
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
 * GET /game/insights: the private answers and the blocks, read by who may see them (rules.md 12 A, 23, 53).
 * A master game and a MASTER_FREE game. Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InsightsFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String[] PLAYERS = {"p-one", "p-two", "p-three", "p-four", "p-five", "p-six"};

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup("master");
    for (String name : PLAYERS) signup(name);
    signup("outsider");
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

  /** A master game with the first {@code count} players; roles and optional setting (null = none). */
  private String create(int count, String roles, String setting) throws Exception {
    return createAs("master", "[" + quoted(PLAYERS, count) + "]", roles, setting);
  }

  /** A MASTER_FREE game: the master is seated too, so seven players for six roles-plus-master. */
  private String createFree(String roles) throws Exception {
    String players = "\"master\", " + quoted(PLAYERS, PLAYERS.length);
    return createAs("master", "[" + players + "]", roles, "MASTER_FREE");
  }

  private static String quoted(String[] names, int count) {
    List<String> items = new ArrayList<>();
    for (int i = 0; i < count; i++) items.add("\"" + names[i] + "\"");
    return String.join(", ", items);
  }

  private String createAs(String user, String players, String roles, String setting) throws Exception {
    String settings = setting == null ? "" : ", \"settings\": [\"" + setting + "\"]";
    String body = "{\"players\": " + players + ", \"roles\": {" + roles + "}" + settings + "}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(user))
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

  /** GET /game/insights/{publicId} as the given user. */
  private ResultActions insightsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/insights/" + publicId).session(sessions.get(user)));
  }

  /** Every living seat without a night power confirms SLEEP: the night closes when all have confirmed (MASTER_FREE). */
  private void sleepers(String publicId) throws Exception {
    for (String user : everyone(publicId)) {
      String json = mockMvc.perform(get("/game/actions/" + publicId).session(sessions.get(user)))
          .andReturn().getResponse().getContentAsString();
      if (((List<?>) JsonPath.read(json, "$.actions[?(@.type == 'SLEEP')]")).isEmpty()) continue;
      play(user, publicId, actions(act(user, "SLEEP", null))).andExpect(status().isOk());
    }
  }

  private List<GamePlayer> seats(String publicId) {
    Game game = gameRepository.findByPublicId(publicId).orElseThrow();
    return gamePlayerRepository.findSeats(game);
  }

  private String userWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .findFirst()
        .orElseThrow()
        .getPlayer()
        .getUsername();
  }

  private List<String> usersWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  /** Every seat, by username, in seat order. */
  private List<String> everyone(String publicId) {
    return seats(publicId).stream().map(gp -> gp.getPlayer().getUsername()).toList();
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

  /** A body with votes, given as pairs of usernames: voter1, target1, voter2, target2, ... */
  private static String votes(String... pairs) {
    List<String> items = new ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2) {
      items.add("{\"voter\": \"%s\", \"target\": \"%s\"}".formatted(pairs[i], pairs[i + 1]));
    }
    return "{\"votes\": [" + String.join(", ", items) + "]}";
  }

  @Test
  void seerAnswer_readByTheSeerAndTheMaster_notByOthers_anonymousIsUnauthorized() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4", null);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    insightsOf(seer, game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
    play("master", game, actions(act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", farmer)))
        .andExpect(status().isOk());

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].player").value(seer))
        .andExpect(jsonPath("$.insights[0].round").value(1))
        .andExpect(jsonPath("$.insights[0].type").value("INVESTIGATE"))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true));
    insightsOf(wolf, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf(farmer, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf("outsider", game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
    insightsOf("master", game).andExpect(jsonPath("$.insights", hasSize(1)));

    mockMvc.perform(get("/game/insights/" + game)).andExpect(status().isUnauthorized());
    insightsOf("master", "nope").andExpect(status().isNotFound());
  }

  @Test
  void afterTheEnd_onlyTheOwnerAndTheMasterSeeTheAnswers() throws Exception {
    String game = create(5, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3", null);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);
    String a = farmers.get(1);
    String b = farmers.get(2);

    play("master", game, actions(act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", dead))).andExpect(status().isOk());
    play("master", game, votes(seer, wolf, dead, wolf, a, wolf, b, a, wolf, b)).andExpect(status().isOk());
    // the wolf goes to the stake and the farmers win: the game is over
    play("master", game, votes(seer, wolf))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    // after the end the answers are still private: the owner and the master (who runs the game) only
    insightsOf(seer, game).andExpect(jsonPath("$.insights", hasSize(1))).andExpect(jsonPath("$.insights[0].player").value(seer));
    insightsOf("master", game).andExpect(jsonPath("$.insights", hasSize(1)));
    insightsOf(a, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf(wolf, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf("outsider", game).andExpect(jsonPath("$.insights", empty()));
  }

  @Test
  void blockedSeer_noAnswer_theRoundIsInBlocked_andTheMasterSeesIt() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 3", null);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play("master", game, actions(act(illusionist, "BLOCK", seer), act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", farmer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.toldBlocked", contains(seer)));

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", empty()))
        .andExpect(jsonPath("$.blocked", hasSize(1)))
        .andExpect(jsonPath("$.blocked[0].player").value(seer))
        .andExpect(jsonPath("$.blocked[0].round").value(1));
    insightsOf(illusionist, game).andExpect(jsonPath("$.blocked", empty()));
    insightsOf("master", game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", hasSize(1)));
  }

  @Test
  void blockedExplorer_exploresAnyway_andIsNotToldNorShownAsBlocked() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"EXPLORER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 3", null);
    String explorer = userWithRole(game, Role.EXPLORER);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play("master", game, actions(act(illusionist, "BLOCK", explorer), act(explorer, "EXPLORE", farmer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.toldBlocked", empty()));

    insightsOf(explorer, game).andExpect(jsonPath("$.blocked", empty()));
    insightsOf("master", game).andExpect(jsonPath("$.blocked", empty()));
  }

  @Test
  void illusionistBlockSetting_hidesTheBlock_andTheMasterTellsNobody() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 3", "ILLUSIONIST_BLOCK");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play("master", game, actions(act(illusionist, "BLOCK", seer), act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", farmer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.toldBlocked", empty()));

    insightsOf(seer, game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
    insightsOf("master", game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
  }

  @Test
  void blockedFarmerWithoutAction_isToldInTheMorning_withoutTheSetting() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 3", null);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String blocked = farmers.get(1);

    play("master", game, actions(act(illusionist, "BLOCK", blocked), act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", farmers.get(0))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.toldBlocked", contains(blocked)));

    insightsOf(blocked, game)
        .andExpect(jsonPath("$.insights", empty()))
        .andExpect(jsonPath("$.blocked", hasSize(1)))
        .andExpect(jsonPath("$.blocked[0].player").value(blocked))
        .andExpect(jsonPath("$.blocked[0].round").value(1));
    insightsOf(seer, game).andExpect(jsonPath("$.insights", hasSize(1))).andExpect(jsonPath("$.blocked", empty()));
  }

  @Test
  void blockedFarmerWithoutAction_withTheSetting_isNotToldAtAll() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 3", "ILLUSIONIST_BLOCK");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String blocked = farmers.get(1);

    play("master", game, actions(act(illusionist, "BLOCK", blocked), act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", farmers.get(0))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.toldBlocked", empty()));

    insightsOf(blocked, game).andExpect(jsonPath("$.blocked", empty()));
  }

  @Test
  void dorkyPointAnswer_isReadByTheDorkyOnly() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"DORKY\": 1, \"FARMER\": 4", null);
    String dorky = userWithRole(game, Role.DORKY);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play("master", game, actions(act(dorky, "POINT", wolf), act(wolf, "MAUL", farmer))).andExpect(status().isOk());

    insightsOf(dorky, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].type").value("POINT"))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true));
    insightsOf(usersWithRole(game, Role.FARMER).get(1), game).andExpect(jsonPath("$.insights", empty()));
  }

  @Test
  void mediumLookOnADeadPlayer_isReadByTheMediumInTheNextMorning() throws Exception {
    String game = create(6, "\"WOLF\": 1, \"MEDIUM\": 1, \"FARMER\": 4", null);
    String medium = userWithRole(game, Role.MEDIUM);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);
    String voted = farmers.get(1);

    play("master", game, actions(act(wolf, "MAUL", dead))).andExpect(status().isOk());
    // the vote: the farmer gets 5 votes, the wolf 1 (second place): a ballot between the two
    play("master", game, votes(medium, voted, wolf, voted, dead, voted, voted, wolf, farmers.get(2), voted, farmers.get(3), voted))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    // the ballot: the alive non-candidates vote, the farmer goes to the stake
    play("master", game, votes(medium, voted, farmers.get(2), voted, farmers.get(3), voted))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eliminated").value(voted))
        // a plain stake: nothing can happen after it, round 2 starts at once
        .andExpect(jsonPath("$.round").value(2));

    play("master", game, actions(act(medium, "LOOK", dead), act(wolf, "MAUL", farmers.get(2)))).andExpect(status().isOk());

    insightsOf(medium, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].round").value(2))
        .andExpect(jsonPath("$.insights[0].type").value("LOOK"))
        .andExpect(jsonPath("$.insights[0].target").value(dead))
        .andExpect(jsonPath("$.insights[0].wolf").value(false));
    insightsOf(farmers.get(3), game).andExpect(jsonPath("$.insights", empty()));
  }

  @Test
  void masterFree_answerAppearsOnlyAfterTheLastConfirmation_andOnlyToTheSeer() throws Exception {
    String game = createFree("\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    insightsOf(seer, game).andExpect(jsonPath("$.insights", empty()));

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(jsonPath("$.subphase").value("VOTE"));
    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].round").value(1))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true));
    for (String user : everyone(game)) {
      if (!user.equals(seer)) insightsOf(user, game).andExpect(jsonPath("$.insights", empty()));
    }
    insightsOf("outsider", game).andExpect(jsonPath("$.insights", empty()));
  }

  @Test
  void masterFree_blockedSeer_isToldInTheMorning() throws Exception {
    String game = createFree("\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(illusionist, game, actions(act(illusionist, "BLOCK", seer))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    insightsOf(seer, game).andExpect(jsonPath("$.blocked", empty()));
    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(jsonPath("$.subphase").value("VOTE"));

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", empty()))
        .andExpect(jsonPath("$.blocked", hasSize(1)))
        .andExpect(jsonPath("$.blocked[0].player").value(seer));
    insightsOf(illusionist, game).andExpect(jsonPath("$.blocked", empty()));
  }
}
