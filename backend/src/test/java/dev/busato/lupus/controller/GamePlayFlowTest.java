package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.not;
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
import dev.busato.lupus.model.GameSubPhase;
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
 * The master plays a game over HTTP: night, votes, ballots, the stake and the victory. Each test runs in
 * a transaction rolled back at the end, so every test creates its own game.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GamePlayFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String[] PLAYERS = {"p-one", "p-two", "p-three", "p-four", "p-five", "p-six"};
  // five seats: a seer, a wolf, three farmers
  private static final String FIVE =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}";
  // five seats: a plague spreader, a wolf, three farmers
  private static final String PLAGUE_FIVE =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
          + "\"roles\": {\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 3}}";
  // six seats: a knight (protects), a wolf, four farmers
  private static final String SIX =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\", \"p-six\"], "
          + "\"roles\": {\"WOLF\": 1, \"KNIGHT\": 1, \"FARMER\": 4}}";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup("master");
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

  /** The master creates a game from the body; returns its publicId. */
  private String create(String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get("master"))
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

  /** The farmers' usernames in seat order. */
  private List<String> farmers(String publicId) {
    return seats(publicId).stream()
        .filter(seat -> seat.getRole() == Role.FARMER)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  private String nameAt(String publicId, int seat) {
    return seats(publicId).stream()
        .filter(gp -> gp.getSeat() == seat)
        .findFirst()
        .orElseThrow()
        .getPlayer()
        .getUsername();
  }

  /** The seer looks at the wolf, the wolf mauls the first farmer. */
  private String nightBody(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    return ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(userWithRole(publicId, Role.SEER), wolf, wolf, farmers(publicId).get(0));
  }

  /** The wolf mauls the first farmer, the spreader anoints the second one (the anointed survives the night). */
  private String plagueNightBody(String publicId) {
    List<String> farmers = farmers(publicId);
    return ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}]}")
        .formatted(userWithRole(publicId, Role.WOLF), farmers.get(0),
            userWithRole(publicId, Role.PLAGUE_SPREADER), farmers.get(1));
  }

  /** The spreader's plague on one player, alone in the request. */
  private String plagueBody(String publicId, String target) {
    return "{\"actions\": [{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}]}"
        .formatted(userWithRole(publicId, Role.PLAGUE_SPREADER), target);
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
  void onlyTheMasterPlays_unknownGameIsNotFound() throws Exception {
    String game = create(FIVE);

    play("p-one", game, nightBody(game)).andExpect(status().isForbidden());
    play("master", "nope", nightBody(game)).andExpect(status().isNotFound());
  }

  @Test
  void night_resolvesTheDeathsAndTheSeerInsight() throws Exception {
    String game = create(FIVE);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = farmers(game).get(0);

    play("master", game, nightBody(game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(farmer)))
        .andExpect(jsonPath("$.insights", hasSize(1)))
        .andExpect(jsonPath("$.insights[0].player").value(seer))
        .andExpect(jsonPath("$.insights[0].target").value(wolf))
        .andExpect(jsonPath("$.insights[0].wolf").value(true))
        .andExpect(jsonPath("$.winner", nullValue()));
  }

  @Test
  void invalidNight_missingSeerAction_isBadRequestAndNothingIsSaved() throws Exception {
    String game = create(FIVE);
    String wolf = userWithRole(game, Role.WOLF);
    String body = "{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}"
        .formatted(wolf, farmers(game).get(0));

    play("master", game, body).andExpect(status().isBadRequest());

    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("master")))
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.round").value(1));
    assertThat(gameActionRepository.findLog(gameRepository.findByPublicId(game).orElseThrow())).isEmpty();
  }

  @Test
  void aWholeRound_voteBallotStakeAndVictory() throws Exception {
    String game = create(FIVE);
    play("master", game, nightBody(game)).andExpect(status().isOk());
    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    String dead = farmers.get(0);
    String a = farmers.get(1);
    String b = farmers.get(2);

    // every seat votes, the dead farmer too: the wolf gets 3 votes, a and b 1 each
    play("master", game, votes(seer, wolf, dead, wolf, a, wolf, b, a, wolf, b))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.eliminated", nullValue()))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, a, b)));

    // ballot 1: only the alive non-candidates vote, here the seer alone: the wolf dies at the stake, no wolves left
    play("master", game, votes(seer, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(wolf))
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("master")))
        .andExpect(jsonPath("$.endedAt", notNullValue()))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    play("master", game, "{}").andExpect(status().isConflict());

    Game saved = gameRepository.findByPublicId(game).orElseThrow();
    List<GameAction> log = gameActionRepository.findLog(saved);
    assertThat(log)
        .filteredOn(action -> action.getType() == ActionType.VOTE && action.getSubphase() == GameSubPhase.VOTE)
        .hasSize(5);
    assertThat(log)
        .filteredOn(action -> action.getType() == ActionType.VOTE && action.getSubphase() == GameSubPhase.BALLOT_1)
        .hasSize(1);
  }

  @Test
  void tiedVotes_goToBallot2_thenOneOfTheTiedGoesToTheStake() throws Exception {
    String game = create(SIX);
    String knight = userWithRole(game, Role.KNIGHT);
    String wolf = userWithRole(game, Role.WOLF);
    String farmer = farmers(game).get(0);
    String s1 = nameAt(game, 1);
    String s2 = nameAt(game, 2);
    String s3 = nameAt(game, 3);
    String s4 = nameAt(game, 4);
    String s5 = nameAt(game, 5);
    String s6 = nameAt(game, 6);

    // the knight protects the farmer the wolf mauls: nobody dies
    String night = ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"PROTECT\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(knight, farmer, wolf, farmer);
    play("master", game, night)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // seats 1 and 2 get two votes each
    play("master", game, votes(s1, s2, s2, s1, s3, s1, s4, s2, s5, s6, s6, s5))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(s1, s2)));

    // ballot 1 is a tie too: the same two go to ballot 2
    play("master", game, votes(s3, s1, s4, s2, s5, s1, s6, s2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_2"))
        .andExpect(jsonPath("$.eliminated", nullValue()))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(s1, s2)));

    // ballot 2 is a tie: one of the two goes to the stake (rule 13)
    play("master", game, votes(s3, s2, s4, s1, s5, s2, s6, s1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(anyOf(is(s1), is(s2))));

    List<GameAction> log = gameActionRepository.findLog(gameRepository.findByPublicId(game).orElseThrow());
    assertThat(log)
        .filteredOn(action -> action.getSubphase() == GameSubPhase.BALLOT_2 && action.getType() == ActionType.VOTE)
        .hasSize(4);
  }

  @Test
  void options_atNight_listTheMaulOfThePackAndTheSeerAction() throws Exception {
    String game = create(FIVE);
    String seer = userWithRole(game, Role.SEER);
    String wolf = userWithRole(game, Role.WOLF);

    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get("master")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.actions[0].type").value("MAUL"))
        .andExpect(jsonPath("$.actions[0].actors", contains(wolf)))
        .andExpect(jsonPath("$.actions[1].type").value("INVESTIGATE"))
        .andExpect(jsonPath("$.actions[1].actors", contains(seer)));

    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get("p-one")))
        .andExpect(status().isForbidden());
  }

  @Test
  void plagueDuringVote_killsTheAnointed_andTheVoteGoesOn() throws Exception {
    String game = create(PLAGUE_FIVE);
    play("master", game, plagueNightBody(game)).andExpect(status().isOk());
    String anointed = farmers(game).get(1);

    // the master reports the plague first: the anointed dies, the subphase stays VOTE
    play("master", game, plagueBody(game, anointed))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", contains(anointed)));

    // the dead anointed still votes, but cannot be voted for; the chain passes the anointing to the neighbours
    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get("master")))
        .andExpect(jsonPath("$.actions[0].type").value("VOTE"))
        .andExpect(jsonPath("$.actions[0].actors", hasItem(anointed)))
        .andExpect(jsonPath("$.actions[0].targets", not(hasItem(anointed))))
        .andExpect(jsonPath("$.actions[1].type").value("PLAGUE"));
  }

  @Test
  void actionsAndVotesInTheSameVoteRequest_isBadRequestAndNothingIsSaved() throws Exception {
    String game = create(PLAGUE_FIVE);
    play("master", game, plagueNightBody(game)).andExpect(status().isOk());
    String anointed = farmers(game).get(1);
    String body = "{\"actions\": [{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}], "
        + "\"votes\": [{\"voter\": \"%s\", \"target\": \"%s\"}]}"
            .formatted(userWithRole(game, Role.PLAGUE_SPREADER), anointed, farmers(game).get(0), anointed);

    play("master", game, body).andExpect(status().isBadRequest());

    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get("master")))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    List<GameAction> log = gameActionRepository.findLog(gameRepository.findByPublicId(game).orElseThrow());
    assertThat(log).noneMatch(action -> action.getSubphase() == GameSubPhase.VOTE);
  }

  @Test
  void plagueInBallot1_leavingOneCandidate_sendsHimToTheStake() throws Exception {
    String game = create(PLAGUE_FIVE);
    play("master", game, plagueNightBody(game)).andExpect(status().isOk());
    List<String> farmers = farmers(game);
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String anointed = farmers.get(1);
    String other = farmers.get(2);

    // the first farmer (dead) votes for the anointed, the anointed and the other get 2 votes each
    play("master", game, votes(farmers.get(0), anointed, anointed, other, other, anointed, wolf, other, spreader, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(anointed, other)));

    // the anointed dies before the ballot: the other is the only candidate left and dies at the stake too
    play("master", game, plagueBody(game, anointed))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(anointed, other)))
        .andExpect(jsonPath("$.eliminated").value(other))
        .andExpect(jsonPath("$.candidates", empty()));
  }

  /** The day of PLAGUE_FIVE after plagueNightBody: F1 (anointed, alive) is the only one left; F2 goes to the stake. */
  private void dayToExtraWithAnointedAlive(String game) throws Exception {
    play("master", game, plagueNightBody(game)).andExpect(status().isOk());
    List<String> farmers = farmers(game);
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String f0 = farmers.get(0);
    String f1 = farmers.get(1);
    String f2 = farmers.get(2);
    play("master", game, votes(f0, f2, wolf, f2, spreader, f2, f1, spreader, f2, spreader))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(f2, spreader)));
    // ballot 1: the alive non-candidates (wolf, F1) vote F2 -> F2 dies at the stake
    play("master", game, votes(wolf, f2, f1, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(f2));
  }

  @Test
  void onlyTheWolfAnointedDiesInVote_farmersWinAtOnce() throws Exception {
    String game = create(PLAGUE_FIVE);
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    // night: the wolf mauls F1, the spreader anoints the wolf (the anointed survives the night)
    play("master", game, ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}]}")
            .formatted(wolf, farmers(game).get(0), spreader, wolf))
        .andExpect(status().isOk());

    // the plague kills the only wolf in the VOTE: the farmers win before any vote
    play("master", game, plagueBody(game, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    play("master", game, "{}").andExpect(status().isConflict());
  }

  @Test
  void plagueInExtraIsInstant_thenAnEmptyRequestClosesTheDay() throws Exception {
    String game = create(PLAGUE_FIVE);
    dayToExtraWithAnointedAlive(game);
    String f1 = farmers(game).get(1);

    // rule 51: the plague in EXTRA kills the anointed at once; the day is still open
    play("master", game, plagueBody(game, f1))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(f1)))
        .andExpect(jsonPath("$.winner", nullValue()));

    // the empty request closes the day: the second round starts with the night
    play("master", game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
  }

  @Test
  void plagueAndRevengeInTheSameExtraRequest_isBadRequest() throws Exception {
    String game = create(PLAGUE_FIVE);
    dayToExtraWithAnointedAlive(game);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String f1 = farmers(game).get(1);

    play("master", game, ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"REVENGE\", \"target\": \"%s\"}]}")
            .formatted(spreader, f1, farmers(game).get(2), f1))
        .andExpect(status().isBadRequest());
  }

  @Test
  void carpenterSavedThenPlagueInExtra_diesOfThePlague() throws Exception {
    // the carpenter is anointed at night, voted to the stake, saved by the wood: the plague in EXTRA still kills him
    String game = create("{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
        + "\"roles\": {\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"CARPENTER\": 1, \"FARMER\": 2}}");
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    String carpenter = userWithRole(game, Role.CARPENTER);
    List<String> farmers = farmers(game);
    play("master", game, ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}]}")
            .formatted(wolf, farmers.get(0), spreader, carpenter))
        .andExpect(status().isOk());

    play("master", game, votes(farmers.get(0), carpenter, spreader, carpenter, carpenter, wolf,
            wolf, carpenter, farmers.get(1), wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(carpenter, wolf)));
    play("master", game, votes(spreader, carpenter, farmers.get(1), carpenter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eliminated").value(carpenter))
        .andExpect(jsonPath("$.deaths", empty()));

    play("master", game, plagueBody(game, carpenter))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(carpenter)))
        .andExpect(jsonPath("$.subphase").value("EXTRA"));
  }

  @Test
  void dorkyPointingTheOnlyWolfTonight_isInThePackForThisMorningsCheck() throws Exception {
    // rule 45: the dorky joins the pack by pointing the wolf tonight; the morning check counts him (2 wolves, 2 others)
    String game = create("{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
        + "\"roles\": {\"WOLF\": 1, \"DORKY\": 1, \"FARMER\": 3}}");
    String wolf = userWithRole(game, Role.WOLF);
    String dorky = userWithRole(game, Role.DORKY);
    play("master", game, ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"POINT\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
            .formatted(dorky, wolf, wolf, farmers(game).get(0)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(farmers(game).get(0))))
        .andExpect(jsonPath("$.winner").value("WOLVES"));
  }
}
