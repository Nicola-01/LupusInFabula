package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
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
import dev.busato.lupus.model.WinFaction;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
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
 * Edge cases of the rewinds, the timer, the skip of the first day, END_GAME and the plague in the day
 * (rules 4, 6, 10, 36, 37, 38, 51). Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameCommandEdgeFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String[] PLAYERS = {"c2-p1", "c2-p2", "c2-p3", "c2-p4", "c2-p5"};
  private static final String PLAYER_LIST = "\"players\": [\"c2-p1\", \"c2-p2\", \"c2-p3\", \"c2-p4\", \"c2-p5\"]";
  // five seats: a seer, a wolf, three farmers
  private static final String FIVE =
      "{" + PLAYER_LIST + ", \"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}}";
  // the same table with a 5 minutes timer
  private static final String FIVE_TIMED =
      "{" + PLAYER_LIST + ", \"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3}, \"timerMinutes\": 5}";
  // five seats: a plague spreader, a wolf, three farmers
  private static final String PLAGUE_FIVE =
      "{" + PLAYER_LIST + ", \"roles\": {\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 3}}";
  // the same table with a 5 minutes timer
  private static final String PLAGUE_FIVE_TIMED =
      "{" + PLAYER_LIST + ", \"roles\": {\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 3}, \"timerMinutes\": 5}";
  // five seats: a carpenter, a wolf, three farmers
  private static final String CARPENTER_FIVE =
      "{" + PLAYER_LIST + ", \"roles\": {\"WOLF\": 1, \"CARPENTER\": 1, \"FARMER\": 3}}";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private GameActionRepository gameActionRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup("c2-master");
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
            .perform(post("/game/create").with(csrf()).session(sessions.get("c2-master"))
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

  /** POST /game/status/{publicId} as the master, with the command and optional minutes. */
  private ResultActions command(String publicId, String command, Integer minutes) throws Exception {
    String body = minutes == null
        ? "{\"command\": \"%s\"}".formatted(command)
        : "{\"command\": \"%s\", \"minutes\": %d}".formatted(command, minutes);
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get("c2-master"))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  private ResultActions command(String publicId, String command) throws Exception {
    return command(publicId, command, null);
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

  /** FIVE: everyone votes the wolf except the wolf, who votes the first farmer alive: candidates [wolf, f1]. */
  private String standardVote(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    String seer = userWithRole(publicId, Role.SEER);
    List<String> farmers = farmers(publicId);
    return votes(seer, wolf, farmers.get(0), wolf, farmers.get(1), wolf, farmers.get(2), wolf, wolf, farmers.get(1));
  }

  /** FIVE, after standardVote: the seer and the second farmer send f1 to the stake (f1 is the candidate). */
  private String ballotSendsF1(String publicId) {
    List<String> farmers = farmers(publicId);
    return votes(userWithRole(publicId, Role.SEER), farmers.get(1), farmers.get(2), farmers.get(1));
  }

  /** FIVE, after standardVote: the seer and the second farmer send the wolf to the stake. */
  private String ballotSendsWolf(String publicId) {
    return votes(userWithRole(publicId, Role.SEER), userWithRole(publicId, Role.WOLF),
        farmers(publicId).get(2), userWithRole(publicId, Role.WOLF));
  }

  /** FIVE: night, standard vote, ballot sends f1 to the stake: the game is in EXTRA, f1 eliminated, not played. */
  private void dayToExtra(String game) throws Exception {
    play("c2-master", game, nightBody(game)).andExpect(status().isOk());
    play("c2-master", game, standardVote(game)).andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    play("c2-master", game, ballotSendsF1(game)).andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"));
  }

  /** CARPENTER_FIVE: the wolf mauls the first farmer; the day: everyone votes the carpenter, except the carpenter. */
  private String carpenterVote(String publicId) {
    String wolf = userWithRole(publicId, Role.WOLF);
    String carpenter = userWithRole(publicId, Role.CARPENTER);
    List<String> farmers = farmers(publicId);
    return votes(farmers.get(0), carpenter, farmers.get(1), carpenter, farmers.get(2), carpenter,
        wolf, carpenter, carpenter, wolf);
  }

  /** CARPENTER_FIVE, after carpenterVote: the two alive farmers send the carpenter to the stake. */
  private String carpenterBallot(String publicId) {
    String carpenter = userWithRole(publicId, Role.CARPENTER);
    List<String> farmers = farmers(publicId);
    return votes(farmers.get(1), carpenter, farmers.get(2), carpenter);
  }

  @Test
  void previousSubphaseFromNight2GoesToBallot1() throws Exception {
    String game = create(FIVE);
    String f1 = farmers(game).get(1);
    dayToExtra(game);
    play("c2-master", game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());

    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.BALLOT_1);
    assertThat(isDead(game, f1)).isFalse();
    assertThat(log(game)).noneMatch(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.BALLOT_1);
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.VOTE && a.getSubphase() == GameSubPhase.VOTE)
        .hasSize(5);
    assertThat(isDead(game, farmers(game).get(0))).isTrue();
  }

  @Test
  void previousSubphaseFromExtraGoesToBallot1() throws Exception {
    String game = create(FIVE);
    String f1 = farmers(game).get(1);
    dayToExtra(game);
    // the stake killed f1 in the ballot request: his death is recorded in EXTRA
    assertThat(isDead(game, f1)).isTrue();

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());

    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.BALLOT_1);
    assertThat(state(game).getEliminatedSeat()).isNull();
    assertThat(isDead(game, f1)).isFalse();
  }

  @Test
  void previousPhaseFromExtraGoesToVote() throws Exception {
    String game = create(FIVE);
    dayToExtra(game);

    command(game, "PREVIOUS_PHASE").andExpect(status().isOk());

    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);
    assertThat(log(game)).noneMatch(a -> a.getType() == ActionType.VOTE);
    assertThat(isDead(game, farmers(game).get(0))).isTrue();
  }

  @Test
  void previousPhaseFromNight2GoesToDay1Vote() throws Exception {
    String game = create(FIVE);
    String f1 = farmers(game).get(1);
    dayToExtra(game);
    play("c2-master", game, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.subphase").value("NIGHT"));

    command(game, "PREVIOUS_PHASE").andExpect(status().isOk());

    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);
    assertThat(isDead(game, f1)).isFalse();
    assertThat(isDead(game, farmers(game).get(0))).isTrue();
    // the night actions of round 1 are still in the log
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.MAUL).hasSize(1);
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.INVESTIGATE).hasSize(1);
  }

  @Test
  void previousSubphaseFromAnEmptyVoteGoesToTheNight() throws Exception {
    String game = create(FIVE);
    play("c2-master", game, nightBody(game)).andExpect(status().isOk());
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());

    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
    assertThat(isDead(game, farmers(game).get(0))).isFalse();
    assertThat(log(game)).isEmpty();
  }

  @Test
  void carpenterSaveIsUndoneWithTheRewind() throws Exception {
    String game = create(CARPENTER_FIVE);
    String wolf = userWithRole(game, Role.WOLF);
    String carpenter = userWithRole(game, Role.CARPENTER);
    play("c2-master", game, "{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}"
            .formatted(wolf, farmers(game).get(0)))
        .andExpect(status().isOk());
    play("c2-master", game, carpenterVote(game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(carpenter, wolf)));
    play("c2-master", game, carpenterBallot(game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(carpenter));

    // the carpenter saves himself at the stake: nobody dies, round 2 starts with the night
    play("c2-master", game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.LAST_CHANCE).hasSize(1);

    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());

    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.BALLOT_1);
    assertThat(log(game)).noneMatch(a -> a.getType() == ActionType.LAST_CHANCE);

    // the same ballot again: the carpenter goes to the stake and the power is not used a second time
    play("c2-master", game, carpenterBallot(game))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"));
    play("c2-master", game, "{}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
  }

  @Test
  void plagueEndsTheGameInVoteAndTheRewindReopensIt() throws Exception {
    String game = create(PLAGUE_FIVE);
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);
    play("c2-master", game, ("{\"actions\": [{\"actor\": \"%s\", \"type\": \"PLAGUE\", \"target\": \"%s\"}, "
            + "{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}")
            .formatted(spreader, wolf, wolf, farmers(game).get(0)))
        .andExpect(status().isOk());

    // the plague in the day kills the only wolf: the farmers win at once (rule 51)
    play("c2-master", game, plagueBody(game, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(wolf)))
        .andExpect(jsonPath("$.winner").value("FARMERS"));

    // rule 38: the rewind goes back to the vote, the day plague is undone and the game reopens
    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isOk());
    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get("c2-master")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.endedAt", nullValue()))
        .andExpect(jsonPath("$.winner", nullValue()));
    assertThat(state(game).getRound()).isEqualTo(1);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.VOTE);
    assertThat(isDead(game, wolf)).isFalse();
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.PLAGUE && a.getSubphase() == GameSubPhase.VOTE)
        .isEmpty();
    assertThat(log(game)).filteredOn(a -> a.getType() == ActionType.PLAGUE && a.getSubphase() == GameSubPhase.NIGHT)
        .hasSize(1);
  }

  @Test
  void plagueInVoteDoesNotRestartTheTimer() throws Exception {
    String game = create(PLAGUE_FIVE_TIMED);
    play("c2-master", game, plagueNightBody(game)).andExpect(status().isOk());
    Instant before = state(game).getDeadline();
    assertThat(before).isNotNull();

    play("c2-master", game, plagueBody(game, farmers(game).get(1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    assertThat(state(game).getDeadline()).isEqualTo(before);
  }

  @Test
  void timerCommandsInExtraAreBadRequest() throws Exception {
    String game = create(FIVE_TIMED);
    dayToExtra(game);

    command(game, "TIMER_EXTEND", 3).andExpect(status().isBadRequest());
    command(game, "TIMER_EXPIRE").andExpect(status().isBadRequest());
  }

  @Test
  void timerExtendOutOfRangeIsBadRequest() throws Exception {
    String game = create(FIVE_TIMED);

    command(game, "TIMER_EXTEND", 0).andExpect(status().isBadRequest());
    command(game, "TIMER_EXTEND", 11).andExpect(status().isBadRequest());
    command(game, "TIMER_EXTEND", 10).andExpect(status().isOk());
  }

  @Test
  void endGameInEverySubphase() throws Exception {
    // at night
    String atNight = create(FIVE_TIMED);
    command(atNight, "END_GAME")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("DRAW"));
    assertThat(state(atNight).getEndedAt()).isNotNull();
    assertThat(state(atNight).getWinner()).isEqualTo(WinFaction.DRAW);
    assertThat(state(atNight).getDeadline()).isNull();

    // in ballot 1
    String inBallot = create(FIVE_TIMED);
    play("c2-master", inBallot, nightBody(inBallot)).andExpect(status().isOk());
    play("c2-master", inBallot, standardVote(inBallot))
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    command(inBallot, "END_GAME")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("DRAW"));
    assertThat(state(inBallot).getDeadline()).isNull();

    // in extra
    String inExtra = create(FIVE_TIMED);
    dayToExtra(inExtra);
    command(inExtra, "END_GAME")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("DRAW"));
    assertThat(state(inExtra).getDeadline()).isNull();
  }

  @Test
  void endedGameRefusesCommandsButRewinds() throws Exception {
    String game = create(FIVE);
    command(game, "END_GAME").andExpect(status().isOk());

    command(game, "END_GAME").andExpect(status().isConflict());
    command(game, "SKIP_DAY").andExpect(status().isConflict());
    command(game, "TIMER_EXPIRE").andExpect(status().isConflict());
    play("c2-master", game, "{}").andExpect(status().isConflict());

    // nothing was recorded before the end: there is nothing to undo
    command(game, "PREVIOUS_SUBPHASE").andExpect(status().isBadRequest());
  }

  @Test
  void skipDayOutsideTheFirstVoteIsBadRequest() throws Exception {
    String game = create(FIVE);
    command(game, "SKIP_DAY").andExpect(status().isBadRequest());

    play("c2-master", game, nightBody(game)).andExpect(status().isOk());
    play("c2-master", game, standardVote(game)).andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    command(game, "SKIP_DAY").andExpect(status().isBadRequest());

    // round 2 is needed for the vote check: FIVE cannot reach a round-2 vote (one wolf against one
    // non-wolf ends the game), so the carpenter table is used: his save keeps the game going.
    // The same users cannot be in two running games: the first one ends first.
    command(game, "END_GAME").andExpect(status().isOk());
    String second = create(CARPENTER_FIVE);
    play("c2-master", second, "{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}"
            .formatted(userWithRole(second, Role.WOLF), farmers(second).get(0)))
        .andExpect(status().isOk());
    play("c2-master", second, carpenterVote(second)).andExpect(status().isOk());
    play("c2-master", second, carpenterBallot(second)).andExpect(status().isOk());
    play("c2-master", second, "{}").andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play("c2-master", second, "{\"actions\": [{\"actor\": \"%s\", \"type\": \"MAUL\", \"target\": \"%s\"}]}"
            .formatted(userWithRole(second, Role.WOLF), farmers(second).get(1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    command(second, "SKIP_DAY").andExpect(status().isBadRequest());
  }

  @Test
  void skipDayAfterAPlagueDeathInVoteIsBadRequest() throws Exception {
    String game = create(PLAGUE_FIVE);
    play("c2-master", game, plagueNightBody(game)).andExpect(status().isOk());
    play("c2-master", game, plagueBody(game, farmers(game).get(1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    command(game, "SKIP_DAY").andExpect(status().isBadRequest());
  }

  @Test
  void skipDayGoesToRound2Night() throws Exception {
    String game = create(FIVE);
    play("c2-master", game, nightBody(game)).andExpect(status().isOk());

    command(game, "SKIP_DAY")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"));
    assertThat(state(game).getRound()).isEqualTo(2);
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
    assertThat(log(game)).noneMatch(a -> a.getType() == ActionType.VOTE);
  }

  @Test
  void emptyBallotAfterPlagueEndsTheDay() throws Exception {
    String game = create(PLAGUE_FIVE);
    play("c2-master", game, plagueNightBody(game)).andExpect(status().isOk());
    List<String> farmers = farmers(game);
    String anointed = farmers.get(1);
    String other = farmers.get(2);
    String wolf = userWithRole(game, Role.WOLF);
    String spreader = userWithRole(game, Role.PLAGUE_SPREADER);

    // everyone votes the anointed, except the anointed, who votes the other farmer: candidates [anointed, other]
    play("c2-master", game, votes(farmers.get(0), anointed, wolf, anointed, spreader, anointed,
            anointed, other, other, anointed))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(anointed, other)));

    // the plague kills the anointed candidate: one candidate is left, he goes to the stake
    play("c2-master", game, plagueBody(game, anointed))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(anointed, other)))
        .andExpect(jsonPath("$.eliminated").value(other))
        .andExpect(jsonPath("$.subphase").value("EXTRA"));
  }
}
