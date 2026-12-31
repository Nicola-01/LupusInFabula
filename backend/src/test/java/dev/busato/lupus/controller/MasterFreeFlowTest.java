package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.not;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import java.time.Instant;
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
 * MASTER_FREE over HTTP (rules.md 12, A-D): every seated player sends his own confirmations, the step
 * resolves with the last one needed. Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MasterFreeFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  // seven seats: the master is one of them
  private static final String[] SEATED = {"master", "p-one", "p-two", "p-three", "p-four", "p-five", "p-six"};

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    for (String name : SEATED) signup(name);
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

  /** A MASTER_FREE game with the given roles (seven cards); the master creates it, optional timer in minutes. */
  private String create(String roles, Integer timerMinutes) throws Exception {
    String timer = timerMinutes == null ? "" : ", \"timerMinutes\": " + timerMinutes;
    String body =
        "{\"players\": [\"master\", \"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\", \"p-six\"], "
            + "\"roles\": {" + roles + "}, \"settings\": [\"MASTER_FREE\"]" + timer + "}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get("master"))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  private String create(String roles) throws Exception {
    return create(roles, null);
  }

  private static final String WOLF_SEER_FARMERS = "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5";

  /** POST /game/actions/{publicId} as the given user. */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private ResultActions actionsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/actions/" + publicId).session(sessions.get(user)));
  }

  /** Every living seat without a night power confirms SLEEP: the night closes when all have confirmed (MASTER_FREE). */
  private void sleepers(String publicId) throws Exception {
    for (String user : everyone(publicId)) {
      String json = actionsOf(user, publicId).andReturn().getResponse().getContentAsString();
      if (((List<?>) JsonPath.read(json, "$.actions[?(@.type == 'SLEEP')]")).isEmpty()) continue;
      play(user, publicId, actions(act(user, "SLEEP", null))).andExpect(status().isOk());
    }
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

  /** A body with one vote. */
  private static String vote(String voter, String target) {
    return "{\"votes\": [{\"voter\": \"%s\", \"target\": \"%s\"}]}".formatted(voter, target);
  }

  /** Sets the role of every seat (bySeat[0] = seat 1): the roles are dealt at random, so the test fixes them. */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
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

  private String nameAt(String publicId, int seat) {
    return seats(publicId).stream().filter(gp -> gp.getSeat() == seat).findFirst().orElseThrow()
        .getPlayer().getUsername();
  }

  /** Every seat, by username, in seat order. */
  private List<String> everyone(String publicId) {
    return seats(publicId).stream().map(gp -> gp.getPlayer().getUsername()).toList();
  }

  /** Makes the running deadline of the game already passed (the test stands in for the clock). */
  private void expireDeadline(String publicId) {
    Game game = gameRepository.findByPublicId(publicId).orElseThrow();
    game.setDeadline(Instant.now().minusSeconds(1));
  }

  /** The seer's question, the wolf's attack, and the spreader and sheriff's answers of a plain night. */
  @Test
  void outsiderIsForbidden_anonymousIsUnauthorized_unknownGameIsNotFound() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String wolf = userWithRole(game, Role.WOLF);

    play("outsider", game, actions(act(wolf, "MAUL", nameAt(game, 1)))).andExpect(status().isForbidden());
    actionsOf("outsider", game).andExpect(status().isForbidden());
    mockMvc
        .perform(post("/game/actions/" + game).with(csrf()).contentType(MediaType.APPLICATION_JSON)
            .content(actions(act(wolf, "MAUL", nameAt(game, 1)))))
        .andExpect(status().isUnauthorized());
    play("master", "nope", actions(act(wolf, "MAUL", nameAt(game, 1)))).andExpect(status().isNotFound());
  }

  @Test
  void actingForSomeoneElse_isBadRequest() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String other = everyone(game).stream().filter(u -> !u.equals(wolf) && !u.equals(seer)).findFirst().orElseThrow();

    play(other, game, actions(act(wolf, "MAUL", nameAt(game, 1)))).andExpect(status().isBadRequest());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
  }

  @Test
  void secondNightConfirmationIsConflict_andThePlayerIsNotChanged() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isConflict());
  }

  @Test
  void nightWaitsForTheLastConfirmation_thenResolvesWithTheDeaths_andHidesInsights() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmer)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.deaths", empty()));

    // the seer confirms last: the night resolves, and the answer carries no insight
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmer)))
        .andExpect(jsonPath("$.insights", empty()))
        .andExpect(jsonPath("$.toldBlocked", empty()));

    List<GameAction> log = gameActionRepository.findLog(gameRepository.findByPublicId(game).orElseThrow());
    assertThat(log).filteredOn(a -> a.getType() == ActionType.INVESTIGATE).singleElement()
        .satisfies(a -> assertThat(a.getSeenWolf()).isTrue());
  }

  @Test
  void pack_disagreementKeepsTheNightOpen_andAReConfirmationAgrees() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolfA = wolves.get(0);
    String wolfB = wolves.get(1);
    String farmerA = usersWithRole(game, Role.FARMER).get(0);
    String farmerB = usersWithRole(game, Role.FARMER).get(1);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolfA))).andExpect(status().isOk());
    play(wolfA, game, actions(act(wolfA, "MAUL", farmerA)))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    // the wolves disagree: still open
    play(wolfB, game, actions(act(wolfB, "MAUL", farmerB)))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.deaths", empty()));
    // wolf B changes his mind to A's attack: the pack agrees and the night resolves
    play(wolfB, game, actions(act(wolfA, "MAUL", farmerA)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmerA)));
  }

  @Test
  void sheriffMustConfirmEvenWithoutShooting() throws Exception {
    String game = create("\"WOLF\": 1, \"SHERIFF\": 1, \"FARMER\": 5");
    String sheriff = userWithRole(game, Role.SHERIFF);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmer)))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(sheriff, game, actions(act(sheriff, "SHOT", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmer)));
  }

  @Test
  void optionsShowOnlyMyActions_andMyPendingConfirmation() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);

    actionsOf(seer, game)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("INVESTIGATE"))
        .andExpect(jsonPath("$.pending", empty()));
    actionsOf(wolf, game)
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("MAUL"))
        .andExpect(jsonPath("$.actions[0].actors", contains(wolf)));

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    actionsOf(seer, game).andExpect(jsonPath("$.pending", hasSize(1)))
        .andExpect(jsonPath("$.pending[0].type").value("INVESTIGATE"));
    actionsOf(wolf, game).andExpect(jsonPath("$.pending", empty()));
  }

  @Test
  void votesResolveWhenTheLastVoterVotes_thenTheStakeIsInstant() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", dead))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());

    // the dead farmer votes too; the wolf votes the seer, everybody else the wolf
    play(wolf, game, vote(wolf, seer)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(seer, game, vote(seer, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    play(dead, game, vote(dead, wolf)).andExpect(jsonPath("$.subphase").value("VOTE"));
    for (String farmer : farmers.subList(1, 4)) {
      play(farmer, game, vote(farmer, wolf)).andExpect(status().isOk());
    }
    // a second vote from the same voter, and a vote in someone else's name
    play(seer, game, vote(seer, wolf)).andExpect(status().isConflict());
    play(farmers.get(1), game, vote(farmers.get(2), wolf)).andExpect(status().isBadRequest());
    play(farmers.get(4), game, vote(farmers.get(4), wolf))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, seer)));
  }

  @Test
  void aBallotStakesTheWolf_andTheVictoryIsInstant() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", dead))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, vote(wolf, seer)).andExpect(status().isOk());
    play(seer, game, vote(seer, wolf)).andExpect(status().isOk());
    play(dead, game, vote(dead, wolf)).andExpect(status().isOk());
    for (String farmer : farmers.subList(1, 4)) play(farmer, game, vote(farmer, wolf)).andExpect(status().isOk());
    play(farmers.get(4), game, vote(farmers.get(4), wolf)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));

    // ballot 1: the candidates (wolf, seer) do not vote; the living farmers do, the last one stakes the wolf
    play(farmers.get(1), game, vote(farmers.get(1), wolf)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), wolf)).andExpect(status().isOk());
    play(farmers.get(3), game, vote(farmers.get(3), wolf)).andExpect(status().isOk());
    play(farmers.get(4), game, vote(farmers.get(4), wolf))
        .andExpect(jsonPath("$.eliminated").value(wolf))
        .andExpect(jsonPath("$.winner").value("FARMERS"));
  }

  @Test
  void plague_oneReportIsNotEnough_majorityKills() throws Exception {
    String game = create("\"PLAGUE_SPREADER\": 1, \"WOLF\": 1, \"FARMER\": 5");
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);
    String anointed = farmers.get(1);

    // the night: the wolf mauls, the spreader anoints (the anointed survives the night)
    sleepers(game);
    play(wolf, game, actions(act(wolf, "MAUL", dead))).andExpect(status().isOk());
    play(spreader, game, actions(act(spreader, "PLAGUE", anointed)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(dead)));

    // six alive: a majority is four reports; a player who is not anointed cannot be reported
    play(farmers.get(2), game, actions(act(farmers.get(2), "PLAGUE", farmers.get(3))))
        .andExpect(status().isBadRequest());
    play(spreader, game, actions(act(spreader, "PLAGUE", anointed)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", empty()));
    play(spreader, game, actions(act(spreader, "PLAGUE", anointed))).andExpect(status().isConflict());
    actionsOf(wolf, game)
        .andExpect(jsonPath("$.plagueReports[0].target").value(anointed))
        .andExpect(jsonPath("$.plagueReports[0].reports").value(1))
        .andExpect(jsonPath("$.plagueReports[0].needed").value(4));

    play(farmers.get(2), game, actions(act(farmers.get(2), "PLAGUE", anointed))).andExpect(status().isOk());
    play(farmers.get(3), game, actions(act(farmers.get(3), "PLAGUE", anointed))).andExpect(status().isOk());
    play(wolf, game, actions(act(wolf, "PLAGUE", anointed)))
        .andExpect(jsonPath("$.deaths", contains(anointed)))
        .andExpect(jsonPath("$.winner", nullValue()));
    actionsOf(wolf, game).andExpect(jsonPath("$.plagueReports", empty()));
  }

  // a dead reporter's report stops counting: the report he made on another anointed drops out with his death
  @Test
  void plague_reportsOfADeadReporterDoNotCount() throws Exception {
    String game = create("\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 5", null);
    fixRoles(game, Role.WOLF, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    String wolf = nameAt(game, 1);
    String spreader = nameAt(game, 2);
    String first = nameAt(game, 3);
    String second = nameAt(game, 4);
    String third = nameAt(game, 5);
    String fourth = nameAt(game, 6);
    String seventh = nameAt(game, 7);

    // night 1: the spreader anoints seat 3, the wolf mauls seat 7
    sleepers(game);
    play(wolf, game, actions(act(wolf, "MAUL", seventh))).andExpect(status().isOk());
    play(spreader, game, actions(act(spreader, "PLAGUE", first)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1: six alive, the majority is four reports: seat 3 dies with the fourth
    play(spreader, game, actions(act(spreader, "PLAGUE", first))).andExpect(jsonPath("$.deaths", empty()));
    play(second, game, actions(act(second, "PLAGUE", first))).andExpect(jsonPath("$.deaths", empty()));
    play(third, game, actions(act(third, "PLAGUE", first))).andExpect(jsonPath("$.deaths", empty()));
    play(fourth, game, actions(act(fourth, "PLAGUE", first))).andExpect(jsonPath("$.deaths", contains(first)));

    // the neighbours of seat 3, the spreader (seat 2) and seat 4, are anointed now; seat 4 reports the spreader
    play(second, game, actions(act(second, "PLAGUE", spreader))).andExpect(jsonPath("$.deaths", empty()));
    actionsOf(third, game)
        .andExpect(jsonPath("$.plagueReports[0].target").value(spreader))
        .andExpect(jsonPath("$.plagueReports[0].reports").value(1))
        .andExpect(jsonPath("$.plagueReports[0].needed").value(3));

    // seat 4 dies (three reports, the wolf among them): his report on the spreader no longer counts
    play(wolf, game, actions(act(wolf, "PLAGUE", second))).andExpect(jsonPath("$.deaths", empty()));
    play(third, game, actions(act(third, "PLAGUE", second))).andExpect(jsonPath("$.deaths", empty()));
    play(fourth, game, actions(act(fourth, "PLAGUE", second))).andExpect(jsonPath("$.deaths", contains(second)));
    actionsOf(third, game).andExpect(jsonPath("$.plagueReports", empty()));
  }

  @Test
  void samVotedOut_takesRevengeInExtra() throws Exception {
    String game = create("\"WOLF\": 1, \"SAM\": 1, \"SEER\": 1, \"FARMER\": 4");
    String sam = userWithRole(game, Role.SAM);
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = usersWithRole(game, Role.FARMER);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmers.get(0)))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    // everyone votes Sam except Sam (votes the wolf) and the wolf (votes Sam, one vote for the wolf)
    play(wolf, game, vote(wolf, sam)).andExpect(status().isOk());
    play(sam, game, vote(sam, wolf)).andExpect(status().isOk());
    play(seer, game, vote(seer, sam)).andExpect(status().isOk());
    play(farmers.get(0), game, vote(farmers.get(0), sam)).andExpect(status().isOk());
    play(farmers.get(1), game, vote(farmers.get(1), sam)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), sam)).andExpect(status().isOk());
    play(farmers.get(3), game, vote(farmers.get(3), sam)).andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    play(seer, game, vote(seer, sam)).andExpect(status().isOk());
    play(farmers.get(1), game, vote(farmers.get(1), sam)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), sam)).andExpect(status().isOk());
    play(farmers.get(3), game, vote(farmers.get(3), sam))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(sam));

    // Sam is dead: the day waits for his revenge
    play(sam, game, actions(act(sam, "REVENGE", farmers.get(1))))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.deaths", contains(farmers.get(1))));
  }

  @Test
  void eliminatedWithoutSam_goesStraightToTheNight() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);
    String victim = farmers.get(1);

    sleepers(game);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolves.get(0)))).andExpect(status().isOk());
    play(wolves.get(0), game, actions(act(wolves.get(0), "MAUL", dead))).andExpect(status().isOk());
    play(wolves.get(1), game, actions(act(wolves.get(0), "MAUL", dead))).andExpect(status().isOk());

    // everyone votes the farmer (the dead one too), the farmer votes the first wolf
    play(wolves.get(0), game, vote(wolves.get(0), victim)).andExpect(status().isOk());
    play(wolves.get(1), game, vote(wolves.get(1), victim)).andExpect(status().isOk());
    play(seer, game, vote(seer, victim)).andExpect(status().isOk());
    play(dead, game, vote(dead, victim)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), victim)).andExpect(status().isOk());
    play(farmers.get(3), game, vote(farmers.get(3), victim)).andExpect(status().isOk());
    play(victim, game, vote(victim, wolves.get(0))).andExpect(jsonPath("$.subphase").value("BALLOT_1"));

    play(wolves.get(1), game, vote(wolves.get(1), victim)).andExpect(status().isOk());
    play(seer, game, vote(seer, victim)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), victim)).andExpect(status().isOk());
    // the stake of a non-Sam player: no EXTRA, the next night starts in this same answer
    play(farmers.get(3), game, vote(farmers.get(3), victim))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.eliminated").value(victim));
  }

  @Test
  void timeout_beforeTheDeadlineOrWithoutTimer_isBadRequest() throws Exception {
    String timed = create(WOLF_SEER_FARMERS, 5);
    String player = "p-one";

    mockMvc.perform(post("/game/status/" + timed).with(csrf()).session(sessions.get(player))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isBadRequest());
    // one open game per master: end this one before the untimed game
    mockMvc.perform(post("/game/status/" + timed).with(csrf()).session(sessions.get("master"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isOk());
    String untimed = create(WOLF_SEER_FARMERS);
    mockMvc.perform(post("/game/status/" + untimed).with(csrf()).session(sessions.get(player))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  void timeout_byASeatedPlayer_resolvesTheNightWithWhatWasSent_otherCommandsAreForbidden() throws Exception {
    String game = create(WOLF_SEER_FARMERS, 5);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(status().isOk());
    // the seer did not confirm: the timer expires, the night closes with the wolf's attack alone
    expireDeadline(game);
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("p-two"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("outsider"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("p-two"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isOk());
    actionsOf("master", game).andExpect(jsonPath("$.subphase").value("VOTE"));
    Game saved = gameRepository.findByPublicId(game).orElseThrow();
    assertThat(gameActionRepository.findLog(saved))
        .filteredOn(a -> a.getType() == ActionType.MAUL)
        .hasSize(1);
  }

  @Test
  void timeout_onTheVote_givesRandomVotesToEveryVoterWhoDidNot() throws Exception {
    String game = create(WOLF_SEER_FARMERS, 5);
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(wolf, game, vote(wolf, seer)).andExpect(status().isOk());
    expireDeadline(game);

    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("p-one"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isOk());
    actionsOf("master", game).andExpect(jsonPath("$.subphase").value(not("VOTE")));
    Game saved = gameRepository.findByPublicId(game).orElseThrow();
    // seven voters in the vote (the dead farmer too): one vote each, the wolf's included
    assertThat(gameActionRepository.findLog(saved))
        .filteredOn(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.VOTE)
        .hasSize(7);
  }

  @Test
  void rewind_deletesTheConfirmationsInProgress() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    // now in the VOTE: a first vote is pending
    play(wolf, game, vote(wolf, seer)).andExpect(status().isOk());
    actionsOf(wolf, game).andExpect(jsonPath("$.pending", hasSize(1)));

    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("master"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"PREVIOUS_SUBPHASE\"}"))
        .andExpect(status().isOk());
    actionsOf(wolf, game)
        .andExpect(jsonPath("$.pending", empty()))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
  }

  @Test
  void theCreatorCanEndTheGame_likeInAGameWithAMaster() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("master"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"END_GAME\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("DRAW"));
  }

  @Test
  void samExtra_reportsKillTheAnointed_subphaseStaysExtra_thenRevengeClosesTheDay() throws Exception {
    String game = create("\"PLAGUE_SPREADER\": 1, \"WOLF\": 1, \"SAM\": 1, \"SEER\": 1, \"FARMER\": 3");
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String wolf = userWithRole(game, Role.WOLF);
    String sam = userWithRole(game, Role.SAM);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = usersWithRole(game, Role.FARMER);
    String dead = farmers.get(0);
    String anointed = farmers.get(1);
    String last = farmers.get(2);

    // night: the wolf mauls, the seer looks at the wolf, the spreader anoints
    sleepers(game);
    play(wolf, game, actions(act(wolf, "MAUL", dead))).andExpect(status().isOk());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    play(spreader, game, actions(act(spreader, "PLAGUE", anointed)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    // VOTE: everybody votes Sam, Sam votes the wolf: Sam and the wolf go to ballot 1
    play(wolf, game, vote(wolf, sam)).andExpect(status().isOk());
    play(sam, game, vote(sam, wolf)).andExpect(status().isOk());
    play(seer, game, vote(seer, sam)).andExpect(status().isOk());
    play(dead, game, vote(dead, sam)).andExpect(status().isOk());
    play(anointed, game, vote(anointed, sam)).andExpect(status().isOk());
    play(last, game, vote(last, sam)).andExpect(status().isOk());
    play(spreader, game, vote(spreader, sam))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(sam, wolf)));
    // ballot 1: the alive non-candidates vote Sam, the last one sends him to the stake
    play(seer, game, vote(seer, sam)).andExpect(status().isOk());
    play(anointed, game, vote(anointed, sam)).andExpect(status().isOk());
    play(last, game, vote(last, sam)).andExpect(status().isOk());
    play(spreader, game, vote(spreader, sam))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(sam));

    // EXTRA: a report and a revenge in one request is refused; the anointed cannot report himself
    play(wolf, game, actions(act(wolf, "PLAGUE", anointed), act(wolf, "REVENGE", last)))
        .andExpect(status().isBadRequest());
    play(anointed, game, actions(act(anointed, "PLAGUE", anointed))).andExpect(status().isBadRequest());

    // five alive: a majority is three reports; the subphase stays EXTRA
    play(spreader, game, actions(act(spreader, "PLAGUE", anointed)))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", empty()));
    play(wolf, game, actions(act(wolf, "PLAGUE", anointed))).andExpect(jsonPath("$.deaths", empty()));
    play(seer, game, actions(act(seer, "PLAGUE", anointed)))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(anointed)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // Sam's revenge closes the day: round 2 starts with the night
    play(sam, game, actions(act(sam, "REVENGE", last)))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.deaths", contains(last)));
  }

  /** Night of the farmers: the night stays open until the last farmer sleeps (every living seat confirms). */
  @Test
  void nightWaitsForTheLastFarmerToSleep() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    List<String> farmers = usersWithRole(game, Role.FARMER);

    play(wolf, game, actions(act(wolf, "MAUL", farmers.get(0)))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    for (String farmer : farmers.subList(0, 4)) {
      play(farmer, game, actions(act(farmer, "SLEEP", null))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    }
    play(farmers.get(4), game, actions(act(farmers.get(4), "SLEEP", null)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmers.get(0))));
  }

  /** SLEEP is for a seat without night power: the seer is refused, and a second SLEEP is a conflict. */
  @Test
  void seerCannotSleep_andASecondSleepIsConflict() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play(seer, game, actions(act(seer, "SLEEP", null))).andExpect(status().isBadRequest());
    play(farmer, game, actions(act(farmer, "SLEEP", null))).andExpect(status().isOk());
    play(farmer, game, actions(act(farmer, "SLEEP", null))).andExpect(status().isConflict());
  }

  /** The farmer is offered SLEEP (required, no target); the seer gets only his investigation. */
  @Test
  void sleepIsOfferedToAFarmerNotToTheSeer() throws Exception {
    String game = create(WOLF_SEER_FARMERS);
    String seer = userWithRole(game, Role.SEER);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    actionsOf(farmer, game)
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("SLEEP"))
        .andExpect(jsonPath("$.actions[0].actors", contains(farmer)))
        .andExpect(jsonPath("$.actions[0].targets", empty()))
        .andExpect(jsonPath("$.actions[0].required").value(true));
    actionsOf(seer, game)
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("INVESTIGATE"));
  }

  /** The timer resolves the night even if the farmers did not sleep. */
  @Test
  void timeoutResolvesTheNightEvenWithMissingSleeps() throws Exception {
    String game = create(WOLF_SEER_FARMERS, 5);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(status().isOk());
    expireDeadline(game);
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("p-one"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isOk());
    actionsOf("master", game).andExpect(jsonPath("$.subphase").value("VOTE"));
  }

  /** The log as the given user reads it (GET /game/logs), as a list of rows. */
  private List<Map<String, Object>> logOf(String user, String publicId) throws Exception {
    String json = mockMvc.perform(get("/game/logs/" + publicId).session(sessions.get(user)))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    return JsonPath.read(json, "$");
  }

  /** Without an illusionist or a kamikaze in the deck the wolves' maul is collective: the actors may differ, the victim decides. */
  @Test
  void collectiveMaul_wolvesWithDifferentActorsAgreeOnTheVictim_theNightResolves() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolfA = wolves.get(0);
    String wolfB = wolves.get(1);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    // the wolves' options: one collective maul, and the pack that may attack is listed to each of them
    actionsOf(wolfA, game)
        .andExpect(jsonPath("$.actions[0].type").value("MAUL"))
        .andExpect(jsonPath("$.actions[0].collective").value(true))
        .andExpect(jsonPath("$.actions[0].actors", containsInAnyOrder(wolfA, wolfB)))
        .andExpect(jsonPath("$.pack", containsInAnyOrder(wolfA, wolfB)));
    // the seer is not in the pack: no pack list, and no collective flag on his own actions
    actionsOf(seer, game)
        .andExpect(jsonPath("$.pack", empty()))
        .andExpect(jsonPath("$.actions[0].collective").value(false));

    play(seer, game, actions(act(seer, "INVESTIGATE", wolfA))).andExpect(status().isOk());
    play(wolfA, game, actions(act(wolfA, "MAUL", farmer))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    // the second wolf names himself as the attacker: the actor is ignored, the same victim agrees
    play(wolfB, game, actions(act(wolfB, "MAUL", farmer)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmer)));

    // the log: the collective maul lists the pack alive that night, the seer sees no maul row, an outsider no night row
    List<Map<String, Object>> rows = logOf(wolfA, game);
    assertThat(rows).filteredOn(r -> "MAUL".equals(r.get("type"))).singleElement()
        .satisfies(r -> assertThat((List<String>) r.get("actors")).containsExactlyInAnyOrder(wolfA, wolfB));
    assertThat(logOf(seer, game)).noneMatch(r -> "MAUL".equals(r.get("type")));
    assertThat(logOf("outsider", game)).noneMatch(r -> "NIGHT".equals(r.get("phase")));
  }

  /** With a kamikaze in the deck the attacker decides: only the wolf that attacks confirms; the night waits for the others. */
  @Test
  void kamikazeInTheDeck_theAttackerAloneConfirms() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"KAMIKAZE\": 1, \"FARMER\": 3");
    String seer = userWithRole(game, Role.SEER);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolfA = wolves.get(0);
    String wolfB = wolves.get(1);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);

    actionsOf(wolfA, game).andExpect(jsonPath("$.actions[0].collective").value(false));
    // wolf B cannot name wolf A as the attacker: the request is refused
    play(wolfB, game, actions(act(wolfA, "MAUL", farmer))).andExpect(status().isBadRequest());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolfA))).andExpect(status().isOk());
    // wolf A attacks alone: the night resolves, wolf B never confirms
    play(wolfA, game, actions(act(wolfA, "MAUL", farmer)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmer)));

    // the row names the one attacker: the log lists him alone
    assertThat(logOf(wolfA, game)).filteredOn(r -> "MAUL".equals(r.get("type"))).singleElement()
        .satisfies(r -> assertThat((List<String>) r.get("actors")).containsExactly(wolfA));
  }

  /** While one wolf's attack stands, another wolf is refused (409); the attacker may replace his own attack. */
  @Test
  void kamikazeInTheDeck_secondWolfRefused_attackerReplacesHisOwn() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"KAMIKAZE\": 1, \"FARMER\": 3");
    String seer = userWithRole(game, Role.SEER);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolfA = wolves.get(0);
    String wolfB = wolves.get(1);
    List<String> farmers = usersWithRole(game, Role.FARMER);

    sleepers(game);

    play(wolfA, game, actions(act(wolfA, "MAUL", farmers.get(0)))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(wolfB, game, actions(act(wolfB, "MAUL", farmers.get(0)))).andExpect(status().isConflict());
    // wolf A changes his own victim while the night is open
    play(wolfA, game, actions(act(wolfA, "MAUL", farmers.get(1)))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(seer, game, actions(act(seer, "INVESTIGATE", wolfA)))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmers.get(1))));
  }

  /** A kamikaze dead by day is still in the deck: the attacker still decides in the next night. */
  @Test
  void kamikazeDeadByDay_stillInTheDeck_theAttackerDecides() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"KAMIKAZE\": 1, \"FARMER\": 3");
    String seer = userWithRole(game, Role.SEER);
    String kamikaze = userWithRole(game, Role.KAMIKAZE);
    List<String> wolves = usersWithRole(game, Role.WOLF);
    String wolfA = wolves.get(0);
    String wolfB = wolves.get(1);
    List<String> farmers = usersWithRole(game, Role.FARMER);

    sleepers(game);
    // night 1: wolf A attacks farmer 0 alone
    play(seer, game, actions(act(seer, "INVESTIGATE", wolfA))).andExpect(status().isOk());
    play(wolfA, game, actions(act(wolfA, "MAUL", farmers.get(0)))).andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1: all vote the kamikaze (the dead farmer too), he votes wolf A: wolf A and the kamikaze go to ballot 1
    play(wolfA, game, vote(wolfA, kamikaze)).andExpect(status().isOk());
    play(wolfB, game, vote(wolfB, kamikaze)).andExpect(status().isOk());
    play(seer, game, vote(seer, kamikaze)).andExpect(status().isOk());
    play(farmers.get(1), game, vote(farmers.get(1), kamikaze)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), kamikaze)).andExpect(status().isOk());
    play(farmers.get(0), game, vote(farmers.get(0), kamikaze)).andExpect(status().isOk());
    play(kamikaze, game, vote(kamikaze, wolfA))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(kamikaze, wolfA)));
    // ballot 1: the others vote the kamikaze out; he dies at the stake, not at night, so no explosion
    play(wolfB, game, vote(wolfB, kamikaze)).andExpect(status().isOk());
    play(seer, game, vote(seer, kamikaze)).andExpect(status().isOk());
    play(farmers.get(1), game, vote(farmers.get(1), kamikaze)).andExpect(status().isOk());
    play(farmers.get(2), game, vote(farmers.get(2), kamikaze))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.eliminated").value(kamikaze));

    // night 2: the kamikaze is dead but still in the deck: wolf B cannot name wolf A as the attacker
    sleepers(game);
    play(wolfA, game, actions(act(wolfA, "MAUL", farmers.get(1)))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(wolfB, game, actions(act(wolfA, "MAUL", farmers.get(1)))).andExpect(status().isBadRequest());
    play(seer, game, actions(act(seer, "INVESTIGATE", wolfA)))
        .andExpect(jsonPath("$.deaths", contains(farmers.get(1))));
  }

  /** Whole-pack attack with a timer: a confirmed attacker counts when the timer ends the night. */
  @Test
  void timeout_withTheAttackerConfirmed_theVictimDies() throws Exception {
    String game = create(WOLF_SEER_FARMERS, 5);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    play(wolf, game, actions(act(wolf, "MAUL", farmer))).andExpect(jsonPath("$.subphase").value("NIGHT"));
    expireDeadline(game);
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("p-one"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isOk());
    actionsOf("master", game).andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(seats(game).stream().filter(gp -> gp.getDeathRound() != null).map(gp -> gp.getPlayer().getUsername()).toList())
        .containsExactly(farmer);
  }

  /** Whole-pack attack with a timer and no confirmed attacker: the timer ends the night with no attack. */
  @Test
  void timeout_withoutAConfirmedAttacker_noOneDies() throws Exception {
    String game = create(WOLF_SEER_FARMERS, 5);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);

    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    expireDeadline(game);
    mockMvc.perform(post("/game/status/" + game).with(csrf()).session(sessions.get("p-one"))
            .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"TIMEOUT\"}"))
        .andExpect(status().isOk());
    actionsOf("master", game).andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(seats(game).stream().filter(gp -> gp.getDeathRound() != null).toList()).isEmpty();
  }

  /** The pack field: a living pack member sees the living pack, any other seat sees an empty list. */
  @Test
  void packField_livingPackForAPackMember_emptyForEveryoneElse() throws Exception {
    String game = create("\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 4");
    String wolfA = usersWithRole(game, Role.WOLF).get(0);
    String wolfB = usersWithRole(game, Role.WOLF).get(1);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    sleepers(game);
    actionsOf(wolfA, game).andExpect(jsonPath("$.pack", containsInAnyOrder(wolfA, wolfB)));
    actionsOf(farmer, game).andExpect(jsonPath("$.pack", empty()));
  }

  /** At night the plague is the spreader's own anointing: only he sees it, with himself among the targets (he may anoint himself). */
  @Test
  void nightPlague_onlyTheSpreaderSeesItAndMayAnointHimself() throws Exception {
    String game = create("\"WOLF\": 1, \"SEER\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 4");
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String farmer = usersWithRole(game, Role.FARMER).get(0);

    actionsOf(seer, game)
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("INVESTIGATE"));
    actionsOf(wolf, game)
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("MAUL"));
    actionsOf(spreader, game)
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("PLAGUE"))
        .andExpect(jsonPath("$.actions[0].actors", contains(spreader)))
        .andExpect(jsonPath("$.actions[0].targets", hasItem(spreader)));

    // the spreader anoints himself: accepted, and the night still waits for the others
    play(spreader, game, actions(act(spreader, "PLAGUE", spreader))).andExpect(status().isOk());
    // the anointing is not a day report: nobody sees it counted, the night is still open
    for (String user : everyone(game)) {
      actionsOf(user, game)
          .andExpect(jsonPath("$.subphase").value("NIGHT"))
          .andExpect(jsonPath("$.plagueReports", empty()));
    }
    play(seer, game, actions(act(seer, "INVESTIGATE", wolf))).andExpect(status().isOk());
    sleepers(game);
    play(wolf, game, actions(act(wolf, "MAUL", farmer)))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
  }
}
