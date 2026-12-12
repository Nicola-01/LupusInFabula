package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.notNullValue;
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
import java.time.Duration;
import java.time.Instant;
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
 * The master's commands over HTTP: timer, skip of the first vote, end, rewinds. Each test runs in a
 * transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameCommandFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String[] PLAYERS = {"p-one", "p-two", "p-three", "p-four", "p-five", "p-six"};
  // five seats: a seer, a wolf, three farmers
  private static final String FIVE =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}";
  // the same table with a 5 minutes timer
  private static final String FIVE_TIMED =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
          + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}, \"timerMinutes\": 5}";
  // five seats: a seer, two wolves, two farmers: the wolves win after the first night (2 against 2)
  private static final String TWO_WOLVES =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
          + "\"roles\": {\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 2}}";
  // five seats: a plague spreader, a wolf, three farmers
  private static final String PLAGUE_FIVE =
      "{\"players\": [\"p-one\", \"p-two\", \"p-three\", \"p-four\", \"p-five\"], "
          + "\"roles\": {\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 3}}";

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

  /** POST /game/status/{publicId} as the given user, with the command and optional minutes. */
  private ResultActions command(String user, String publicId, String command, Integer minutes) throws Exception {
    String body = minutes == null
        ? "{\"command\": \"%s\"}".formatted(command)
        : "{\"command\": \"%s\", \"minutes\": %d}".formatted(command, minutes);
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private ResultActions command(String publicId, String command) throws Exception {
    return command("master", publicId, command, null);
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

  private boolean isDead(String publicId, String username) {
    return seats(publicId).stream()
        .filter(seat -> seat.getPlayer().getUsername().equals(username))
        .findFirst()
        .orElseThrow()
        .getDeathRound() != null;
  }

  /** The seer looks at the wolf, the wolf mauls the first farmer. */
  private String nightBody(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    return ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(userWithRole(publicId, Role.SEER), wolf, wolf, farmers(publicId).get(0));
  }

  /** The wolf mauls the first farmer, the spreader anoints the second one. */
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

  /** The votes that send the wolf to ballot 1 (the seer, the wolf and one farmer alive, one farmer dead). */
  private String voteToBallot1(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    String seer = userWithRole(publicId, Role.SEER);
    List<String> farmers = farmers(publicId);
    return votes(seer, wolf, farmers.get(0), wolf, farmers.get(1), wolf, farmers.get(2), farmers.get(1), wolf, farmers.get(2));
  }

  private static void assertAbout(Instant actual, Instant expected) {
    assertThat(Duration.between(expected, actual).abs()).isLessThan(Duration.ofSeconds(1));
  }

  @Test
  void onlyTheMasterCommands_unknownGameIsNotFound() throws Exception {
    String game = create("master", FIVE);

    command("p-one", game, "END_GAME", null).andExpect(status().isForbidden());
    command("master", "nope", "END_GAME", null).andExpect(status().isNotFound());
  }

  @Test
  void endGame_isADraw_andTheEndedGameRefusesTheTimer() throws Exception {
    String game = create("master", FIVE);

    command(game, "END_GAME").andExpect(status().isOk()).andExpect(jsonPath("$.winner").value("DRAW"));
    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("master")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.endedAt", notNullValue()));

    command(game, "TIMER_EXPIRE").andExpect(status().isConflict());
  }

  @Test
  void timer_startsAtCreation_restartsInEachSubphase_andStopsInExtra() throws Exception {
    String game = create("master", FIVE_TIMED);
    Instant first = state(game).getDeadline();
    assertThat(first).isNotNull();
    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("master")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.timerMinutes").value(5))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.deadline", notNullValue()));

    play("master", game, nightBody(game)).andExpect(status().isOk());
    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("master")))
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    Instant afterNight = state(game).getDeadline();
    assertThat(afterNight).isAfter(first);

    String wolf = userWithRole(game, Role.WOLF);
    String seer = userWithRole(game, Role.SEER);
    List<String> farmers = farmers(game);
    // a tie between the wolf and a farmer goes to ballot 1; the seer alone votes there: the wolf goes to the stake
    play("master", game, voteToBallot1(game)).andExpect(status().isOk());
    play("master", game, votes(seer, wolf)).andExpect(status().isOk()).andExpect(jsonPath("$.subphase").value("EXTRA"));
    assertThat(state(game).getDeadline()).isNull();
    assertThat(farmers).hasSize(3);
  }

  @Test
  void timerExtend_addsMinutes_andExpireNeedsARunningTimer() throws Exception {
    String game = create("master", FIVE_TIMED);
    Instant before = state(game).getDeadline();

    command("master", game, "TIMER_EXTEND", 3).andExpect(status().isOk());
    assertAbout(state(game).getDeadline(), before.plus(Duration.ofMinutes(3)));

    command("master", game, "TIMER_EXTEND", null).andExpect(status().isBadRequest());

    command(game, "TIMER_EXPIRE").andExpect(status().isOk());
    assertThat(state(game).getDeadline()).isBeforeOrEqualTo(Instant.now());

    // after the expiry the extension counts from now
    command("master", game, "TIMER_EXTEND", 2).andExpect(status().isOk());
    assertAbout(state(game).getDeadline(), Instant.now().plus(Duration.ofMinutes(2)));
  }

  @Test
  void timerCommands_withoutTimer_areBadRequest() throws Exception {
    String game = create("master", FIVE);

    command(game, "TIMER_EXPIRE").andExpect(status().isBadRequest());
    command("master", game, "TIMER_EXTEND", 3).andExpect(status().isBadRequest());
  }

  @Test
  void skipDay_onlyOnTheFirstDayBeforeAnyVote() throws Exception {
    String game = create("master", FIVE);

    command(game, "SKIP_DAY").andExpect(status().isBadRequest());

    play("master", game, nightBody(game)).andExpect(status().isOk());
    command(game, "SKIP_DAY").andExpect(status().isOk()).andExpect(jsonPath("$.round").value(2));
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
    assertThat(state(game).getPhase().name()).isEqualTo("NIGHT");
  }

  @Test
  void skipDay_afterAVote_isBadRequest() throws Exception {
    String game = create("master", FIVE);
    play("master", game, nightBody(game)).andExpect(status().isOk());
    play("master", game, voteToBallot1(game)).andExpect(status().isOk());

    command(game, "SKIP_DAY").andExpect(status().isBadRequest());
  }

  @Test
  void previousSubphase_inBallot1_redoesTheVote() throws Exception {
    String game = create("master", FIVE);
    play("master", game, nightBody(game)).andExpect(status().isOk());
    play("master", game, voteToBallot1(game)).andExpect(status().isOk());

    // nothing recorded in ballot 1: back to the vote, whose votes are deleted
    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);
    assertThat(log(game)).noneMatch(a -> a.getType() == ActionType.VOTE);
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.MAUL).hasSize(1);

    play("master", game, voteToBallot1(game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
  }

  @Test
  void plagueInVote_thenPreviousSubphase_restoresTheAnointed() throws Exception {
    String game = create("master", PLAGUE_FIVE);
    play("master", game, plagueNightBody(game)).andExpect(status().isOk());
    String anointed = farmers(game).get(1);
    play("master", game, plagueBody(game, anointed))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    assertThat(isDead(game, anointed)).isTrue();

    // the plague is something recorded in the vote: the vote is redone, the anointed is alive again
    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);
    assertThat(isDead(game, anointed)).isFalse();
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.PLAGUE).hasSize(1);
  }

  @Test
  void previousPhase_inVote_goesBackToTheNight_undoingTheNightDeaths() throws Exception {
    String game = create("master", FIVE);
    String farmer = farmers(game).get(0);
    play("master", game, nightBody(game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths[0]").value(farmer));

    command(game, "PREVIOUS_PHASE").andExpect(status().isOk());
    assertThat(state(game).getPhase().name()).isEqualTo("NIGHT");
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(isDead(game, farmer)).isFalse();
    assertThat(log(game)).isEmpty();
  }

  @Test
  void gameEndedAtNight_previousSubphase_reopensIt() throws Exception {
    String game = create("master", TWO_WOLVES);
    String farmer = farmers(game).get(0);
    String wolf = userWithRole(game, Role.WOLF);
    String body = ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"INVESTIGATE\", \"target\": \"%s\"}, "
        + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
        .formatted(userWithRole(game, Role.SEER), wolf, wolf, farmer);
    play("master", game, body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("WOLVES"));

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());
    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("master")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.endedAt", nullValue()))
        .andExpect(jsonPath("$.winner", nullValue()));
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
    assertThat(isDead(game, farmer)).isFalse();
    assertThat(log(game)).isEmpty();
  }

  @Test
  void previousAtTheStart_hasNothingToUndo() throws Exception {
    String game = create("master", FIVE);

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isBadRequest());
    command(game, "PREVIOUS_PHASE").andExpect(status().isBadRequest());
  }

  @Test
  void rewind_touchesOnlyThisGame() throws Exception {
    signup("master2");
    for (String name : new String[] {"q-one", "q-two", "q-three", "q-four"}) signup(name);
    String first = create("master", FIVE);
    String second =
        create("master2", "{\"players\": [\"q-one\", \"q-two\", \"q-three\", \"q-four\", \"p-six\"], "
            + "\"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}");
    play("master", first, nightBody(first)).andExpect(status().isOk());
    play("master2", second, nightBody(second)).andExpect(status().isOk());
    int secondLog = log(second).size();

    command(first, "PREVIOUS_SUBPHASE").andExpect(status().isOk());

    assertThat(log(first)).isEmpty();
    assertThat(log(second)).hasSize(secondLog);
  }
}
