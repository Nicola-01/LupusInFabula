package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Edge cases of the private answers (GET /game/insights) and of the role visibility, in a master game and in
 * MASTER_FREE (rules.md 12: 23, 50, 53, MASTER_FREE A; expected-behavior.md 3 and 4). Each test runs in a
 * transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InsightsEdgeFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String BOSS = "in-boss";
  private static final String OUTSIDER = "in-out";
  // a master game: the master is not seated
  private static final String MASTER_PLAYERS =
      "\"in-p1\", \"in-p2\", \"in-p3\", \"in-p4\", \"in-p5\", \"in-p6\"";
  // a MASTER_FREE game: the master is one of the seven seats
  private static final String FREE_PLAYERS = "\"in-boss\", " + MASTER_PLAYERS;

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(BOSS);
    for (int i = 1; i <= 6; i++) signup("in-p" + i);
    signup(OUTSIDER);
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

  /** A game created by the boss, with the given seats, roles and settings (none if empty). */
  private String create(String players, String roles, String... settings) throws Exception {
    String list = java.util.Arrays.stream(settings).map(s -> "\"" + s + "\"").collect(Collectors.joining(", "));
    String settingsJson = settings.length == 0 ? "" : ", \"settings\": [" + list + "]";
    String body = "{\"players\": [" + players + "], \"roles\": {" + roles + "}" + settingsJson + "}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(BOSS))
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

  /** POST /game/status/{publicId} with a command, as the given user. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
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
    return usersWithRole(publicId, role).get(0);
  }

  private List<String> usersWithRole(String publicId, Role role) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == role)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  private Role roleOf(String publicId, String username) {
    return seats(publicId).stream()
        .filter(seat -> seat.getPlayer().getUsername().equals(username))
        .findFirst()
        .orElseThrow()
        .getRole();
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
    List<String> items = new java.util.ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2) {
      items.add("{\"voter\": \"%s\", \"target\": \"%s\"}".formatted(pairs[i], pairs[i + 1]));
    }
    return "{\"votes\": [" + String.join(", ", items) + "]}";
  }

  /** The insights field of a POST response may be absent or empty: no answer is given away. */
  private static void assertNoAnswers(String body, String field) {
    Configuration lenient = Configuration.builder().options(Option.SUPPRESS_EXCEPTIONS).build();
    Object value = JsonPath.using(lenient).parse(body).read("$." + field);
    assertThat(value == null || ((List<?>) value).isEmpty()).as("%s in the POST response", field).isTrue();
  }

  /**
   * The role of each seat as the viewer may see it: his own, and the pack (wolves) or the masons (masons) if he
   * is one of them. Checks GET /game/players and returns the usernames whose role he sees.
   */
  @SuppressWarnings("unchecked")
  private Set<String> assertRolesSeenBy(String viewer, String publicId) throws Exception {
    Map<String, Role> real = new HashMap<>();
    seats(publicId).forEach(gp -> real.put(gp.getPlayer().getUsername(), gp.getRole()));
    Role own = real.get(viewer);
    Set<String> visible =
        (own == Role.WOLF || own == Role.MASON)
            ? real.entrySet().stream().filter(e -> e.getValue() == own).map(Map.Entry::getKey)
                .collect(Collectors.toSet())
            : Set.of(viewer);

    String body =
        mockMvc
            .perform(get("/game/players/" + publicId).session(sessions.get(viewer)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    List<Map<String, Object>> players = JsonPath.read(body, "$");
    assertThat(players).hasSize(real.size());
    for (Map<String, Object> player : players) {
      String name = (String) player.get("username");
      if (visible.contains(name)) {
        assertThat(player.get("role")).as("%s sees the role of %s", viewer, name).isEqualTo(real.get(name).name());
      } else {
        assertThat(player.get("role")).as("%s must not see the role of %s", viewer, name).isNull();
      }
    }
    return visible;
  }

  @Test
  void masterFree_wolfClosingTheNightGetsNoInsights() throws Exception {
    String game = create(FREE_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5", "MASTER_FREE");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    String body =
        play(wolf, game, actions(act(wolf, "MAUL", farmer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.subphase").value("VOTE"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertNoAnswers(body, "insights");
    assertNoAnswers(body, "toldBlocked");

    insightsOf(wolf, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf(farmer, game).andExpect(jsonPath("$.insights", empty()));
    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].round").value(1))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true));
  }

  @Test
  void masterFree_insightsDuringTheNightAreEmpty() throws Exception {
    String game = create(FREE_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5", "MASTER_FREE");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    insightsOf(seer, game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
  }

  @Test
  void masterFree_illusionistBlockSettingHidesTheBlock() throws Exception {
    String game =
        create(FREE_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 4",
            "MASTER_FREE", "ILLUSIONIST_BLOCK");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(illusionist, game, actions(act(illusionist, "BLOCK", seer))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(jsonPath("$.subphase").value("VOTE"));

    insightsOf(seer, game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
  }

  @Test
  void masterFree_blockedSeerWithoutTheSetting_isToldInTheMorning() throws Exception {
    String game =
        create(FREE_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"ILLUSIONIST\": 1, \"FARMER\": 4", "MASTER_FREE");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String illusionist = userWithRole(game, Role.ILLUSIONIST);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(illusionist, game, actions(act(illusionist, "BLOCK", seer))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(jsonPath("$.subphase").value("VOTE"));

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", empty()))
        .andExpect(jsonPath("$.blocked", hasSize(1)))
        .andExpect(jsonPath("$.blocked[0].player").value(seer))
        .andExpect(jsonPath("$.blocked[0].round").value(1));
  }

  @Test
  void answersAccumulateOverRounds_seenBySeerAndMaster_notByWolfOrFarmer() throws Exception {
    String game = create(MASTER_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String f1 = farmers.get(0);
    String f2 = farmers.get(1);
    String f3 = farmers.get(2);
    String f4 = farmers.get(3);

    // night 1: the seer looks at a farmer, the wolf mauls F2
    play(BOSS, game, actions(act(seer, "INVESTIGATE", f1), act(wolf, "MAUL", f2))).andExpect(status().isOk());

    // day 1: every seat votes; F3 has 5 votes and F4 one (from F3 itself), so F3 and F4 go to a ballot
    play(BOSS, game, votes(wolf, f3, seer, f3, f1, f3, f2, f3, f4, f3, f3, f4))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", hasItems(f3, f4)));
    // the ballot: the alive non-candidates (wolf, seer, F1; F2 is dead) vote F3, which stakes him
    String day =
        play(BOSS, game, votes(wolf, f3, seer, f3, f1, f3))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eliminated").value(f3))
            .andReturn()
            .getResponse()
            .getContentAsString();
    if ("EXTRA".equals(JsonPath.read(day, "$.subphase"))) {
      day = play(BOSS, game, "{}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    assertThat(JsonPath.<Integer>read(day, "$.round")).as(day).isEqualTo(2);

    // night 2: the seer looks at the wolf, the wolf mauls F4
    play(BOSS, game, actions(act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", f4))).andExpect(status().isOk());

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(2)))
        .andExpect(jsonPath("$.insights[?(@.round==1)].target", hasItem(f1)))
        .andExpect(jsonPath("$.insights[?(@.round==1)].wolf", hasItem(false)))
        .andExpect(jsonPath("$.insights[?(@.round==2)].target", hasItem(wolf)))
        .andExpect(jsonPath("$.insights[?(@.round==2)].wolf", hasItem(true)));
    insightsOf(BOSS, game)
        .andExpect(jsonPath("$.insights", hasSize(2)))
        .andExpect(jsonPath("$.insights[?(@.round==1)].player", hasItem(seer)))
        .andExpect(jsonPath("$.insights[?(@.round==2)].player", hasItem(seer)));
    insightsOf(wolf, game).andExpect(jsonPath("$.insights", empty()));
  }

  @Test
  void outsiderSeesNothing_evenAfterTheEndedGame_ownerKeepsHisOwn() throws Exception {
    String game = create(MASTER_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play(BOSS, game, actions(act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", farmer))).andExpect(status().isOk());
    insightsOf(OUTSIDER, game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));

    command(BOSS, game, "END_GAME").andExpect(status().isOk());
    insightsOf(OUTSIDER, game).andExpect(jsonPath("$.insights", empty())).andExpect(jsonPath("$.blocked", empty()));
    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].player").value(seer));
    insightsOf(BOSS, game).andExpect(jsonPath("$.insights", hasSize(1)));
  }

  @Test
  void masterFree_rolesDoNotLeak_eachSeesOnlyHisOwnAndHisCompanions() throws Exception {
    String game =
        create(FREE_PLAYERS, "\"WOLF\": 2, \"SEER\": 1, \"MASON\": 2, \"FARMER\": 2", "MASTER_FREE");

    for (String user : everyone(game)) {
      Role role = roleOf(game, user);
      Set<String> seen = assertRolesSeenBy(user, game);
      int expected = role == Role.WOLF || role == Role.MASON ? 2 : 1;
      assertThat(seen).as("the roles %s sees", user).hasSize(expected);
    }
  }

  @Test
  void masterFree_deadPlayerKeepsHisView() throws Exception {
    String game = create(FREE_PLAYERS, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5", "MASTER_FREE");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "MAUL", seer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", hasItem(seer)));

    insightsOf(seer, game)
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].round").value(1))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true));
    assertRolesSeenBy(seer, game);
  }
}
