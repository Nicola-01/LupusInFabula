package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
 * The eleven new roles over HTTP (docs/new-roles-api.md): the log fields landedOn, outcome and seen, the marks endpoint,
 * the count of the options, and the MASTER_FREE confirmation of several targets. Master-run games use the master's
 * whole night in one request; MASTER_FREE games use one confirmation per player. Each test runs in a transaction
 * rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NewRolesFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "nrf-master";
  private static final String BOSS = "nrf-boss";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    signup(BOSS);
    for (int i = 1; i <= 9; i++) signup("nrf-p" + i);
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

  /** A game with a master (not seated) and seven players nrf-p1..nrf-p7; the deck must add up to seven. */
  private String create(String roles) throws Exception {
    return create(7, roles);
  }

  /** A game with a master (not seated) and the players nrf-p1..nrfPCount; the deck must add up to the same number. */
  private String create(int count, String roles) throws Exception {
    String names = IntStream.rangeClosed(1, count)
        .mapToObj(i -> "\"nrf-p" + i + "\"")
        .collect(Collectors.joining(", "));
    String body = "{\"players\": [" + names + "], \"roles\": {" + roles + "}}";
    return createFrom(MASTER, body);
  }

  /** A MASTER_FREE game: the creator BOSS is seated, with the players nrf-p1..nrf-p6. */
  private String createMasterFree(String roles) throws Exception {
    String body = "{\"players\": [\"nrf-boss\", \"nrf-p1\", \"nrf-p2\", \"nrf-p3\", \"nrf-p4\", \"nrf-p5\", \"nrf-p6\"], "
        + "\"roles\": {" + roles + "}, \"settings\": [\"MASTER_FREE\"]}";
    return createFrom(BOSS, body);
  }

  private String createFrom(String creator, String body) throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(creator))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    // as in production: the following reads come from the database
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** Sets the role of every seat (bySeat[0] = seat 1): the roles are dealt at random, so the test fixes them. */
  private void fixRoles(String publicId, Role... bySeat) {
    for (GamePlayer gp : seats(publicId)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  private Game state(String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow();
  }

  /** The seats in seat order. */
  private List<GamePlayer> seats(String publicId) {
    return gamePlayerRepository.findSeats(state(publicId)).stream()
        .sorted(Comparator.comparingInt(GamePlayer::getSeat))
        .toList();
  }

  /** The usernames in seat order: index 0 is seat 1. */
  private List<String> table(String publicId) {
    return seats(publicId).stream().map(gp -> gp.getPlayer().getUsername()).toList();
  }

  /** POST /game/actions/{publicId} as the given user (the master in a game with a master). */
  private ResultActions play(String user, String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** The master plays the whole night (a game with a master). */
  private ResultActions step(String publicId, String body) throws Exception {
    return play(MASTER, publicId, body);
  }

  /** POST /game/status/{publicId} as the given user, with the command. */
  private ResultActions command(String user, String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(user))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** GET /game/actions/{publicId} as the given user. */
  private String optionsOf(String user, String publicId) throws Exception {
    return mockMvc.perform(get("/game/actions/" + publicId).session(sessions.get(user)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  }

  /** Every living seat without a night power confirms SLEEP (MASTER_FREE): the night closes when all have confirmed. */
  private void sleepers(String publicId) throws Exception {
    for (String user : table(publicId)) {
      List<?> sleep = JsonPath.read(optionsOf(user, publicId), "$.actions[?(@.type == 'SLEEP')]");
      if (sleep.isEmpty()) continue;
      play(user, publicId, actions(act(user, "SLEEP", null))).andExpect(status().isOk());
    }
  }

  /** One night action as JSON; target null = no target. */
  private static String act(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": %s}"
        .formatted(actor, type, target == null ? "null" : "\"" + target + "\"");
  }

  /** A body with the actions, given as already formatted items. */
  private static String actions(String... items) {
    return "{\"actions\": [" + String.join(", ", items) + "]}";
  }

  /** GET /game/logs/{publicId}: as the given user, or anonymous when user is null. */
  private List<Map<String, Object>> rows(String user, String publicId) throws Exception {
    var request = get("/game/logs/" + publicId);
    if (user != null) request.session(sessions.get(user));
    String json = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return JsonPath.read(json, "$");
  }

  /** The rows of one action type, in log order. */
  private static List<Map<String, Object>> ofType(List<Map<String, Object>> rows, String type) {
    return rows.stream().filter(row -> type.equals(row.get("type"))).toList();
  }

  /** GET /game/marks/{publicId} as the given user, or anonymous when user is null: the marks and pointsNeeded. */
  private Map<String, Object> marks(String user, String publicId) throws Exception {
    var request = get("/game/marks/" + publicId);
    if (user != null) request.session(sessions.get(user));
    String json = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return JsonPath.read(json, "$");
  }

  /** The marks of a response as "TYPE|owner|target|round" (owner "null" when hidden), in response order. */
  private static List<String> keys(Map<String, Object> response) {
    List<String> keys = new ArrayList<>();
    List<Map<String, Object>> marks = JsonPath.read(response, "$.marks");
    for (Map<String, Object> mark : marks) {
      keys.add(mark.get("type") + "|" + mark.get("owner") + "|" + mark.get("target") + "|" + mark.get("round"));
    }
    return keys;
  }

  // a swap, the innkeeper's invitation, the watch and the track

  @Test
  void swapLandsOnTheRealTarget_masterSeesIt_thePlayerSeesOnlyHisChoice() throws Exception {
    String game = create("\"WOLF\": 1, \"FERRYMAN\": 1, \"WATCHMAN\": 1, \"FARMER\": 4");
    fixRoles(game, Role.WOLF, Role.FERRYMAN, Role.FARMER, Role.FARMER, Role.WATCHMAN, Role.FARMER, Role.FARMER);
    List<String> n = table(game);

    // the wolf mauls seat 3, the ferryman swaps seats 3 and 4: the maul lands on seat 4
    step(game, actions(
            act(n.get(0), "MAUL", n.get(2)),
            act(n.get(1), "SWAP", n.get(2)),
            act(n.get(1), "SWAP", n.get(3)),
            act(n.get(4), "WATCH", n.get(3))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", org.hamcrest.Matchers.contains(n.get(3))));

    Map<String, Object> maul = ofType(rows(MASTER, game), "MAUL").get(0);
    assertThat(maul.get("target")).isEqualTo(n.get(2));
    assertThat(maul.get("landedOn")).isEqualTo(n.get(3));

    // the wolf sent seat 3 and reads seat 3 (he is not told about the swap)
    Map<String, Object> wolfMaul = ofType(rows(n.get(0), game), "MAUL").get(0);
    assertThat(wolfMaul.get("target")).isEqualTo(n.get(2));
    assertThat(wolfMaul.get("landedOn")).isNull();
    assertThat(wolfMaul.get("outcome")).isNull();

    // a farmer sees no night action of the others
    assertThat(ofType(rows(n.get(2), game), "MAUL")).isEmpty();

    // the watchman watches seat 4: the wolf and the ferryman went there (the ferryman's swap is a visit to both targets)
    Map<String, Object> watch = ofType(rows(MASTER, game), "WATCH").get(0);
    assertThat(watch.get("seen")).isEqualTo(List.of(n.get(0), n.get(1)));
    assertThat(watch.get("landedOn")).isNull();
    Map<String, Object> ownWatch = ofType(rows(n.get(4), game), "WATCH").get(0);
    assertThat(ownWatch.get("seen")).isEqualTo(List.of(n.get(0), n.get(1)));
  }

  @Test
  void outcomeAndSeen_onlyForTheActor_andTheWatchedVisitorsAndTrackedHouses() throws Exception {
    String game = create("\"WOLF\": 1, \"INNKEEPER\": 1, \"WATCHMAN\": 1, \"TRACKER\": 1, \"HARLOT\": 1, \"FARMER\": 2");
    fixRoles(game, Role.WOLF, Role.INNKEEPER, Role.WATCHMAN, Role.TRACKER, Role.HARLOT, Role.FARMER, Role.FARMER);
    List<String> n = table(game);

    // the innkeeper invites the watchman: his watch has no effect (INVITED); the tracker follows the harlot, who visits seat 7
    step(game, actions(
            act(n.get(0), "MAUL", n.get(5)),
            act(n.get(1), "INVITE", n.get(2)),
            act(n.get(2), "WATCH", n.get(4)),
            act(n.get(3), "TRACK", n.get(4)),
            act(n.get(4), "VISIT", n.get(6))))
        .andExpect(status().isOk());

    // the master sees everything: the tracker's houses, and the watch that was sent away
    List<Map<String, Object>> master = rows(MASTER, game);
    Map<String, Object> track = ofType(master, "TRACK").get(0);
    assertThat(track.get("seen")).isEqualTo(List.of(n.get(6)));
    assertThat(track.get("outcome")).isNull();
    Map<String, Object> watch = ofType(master, "WATCH").get(0);
    assertThat(watch.get("outcome")).isEqualTo("INVITED");
    assertThat(watch.get("seen")).isNull();

    // the watchman, who was invited, knows his watch was sent away and sees no names
    Map<String, Object> ownWatch = ofType(rows(n.get(2), game), "WATCH").get(0);
    assertThat(ownWatch.get("outcome")).isEqualTo("INVITED");
    assertThat(ownWatch.get("seen")).isNull();

    // the tracker sees his own houses; the innkeeper does not see the watch or the track of the others
    assertThat(ofType(rows(n.get(3), game), "TRACK").get(0).get("seen")).isEqualTo(List.of(n.get(6)));
    List<Map<String, Object>> innkeeper = rows(n.get(1), game);
    assertThat(ofType(innkeeper, "WATCH")).isEmpty();
    assertThat(ofType(innkeeper, "TRACK")).isEmpty();
    assertThat(ofType(innkeeper, "INVITE").get(0).get("seen")).isNull();

    // the anonymous passer-by sees neither
    assertThat(ofType(rows(null, game), "TRACK")).isEmpty();
    assertThat(ofType(rows(null, game), "WATCH")).isEmpty();

    // no vulture: no points needed for anybody
    assertThat(marks(MASTER, game).get("pointsNeeded")).isNull();
  }

  // the marks

  /**
   * Night 1 of the marks game (nine seats, a game with a master; nine seats because the deck must be balanced): the wolf
   * kills seat 7, the piper charms seats 3 and 8 (two a night from eight players), the gambler bets on the innkeeper
   * (seat 6), the vulture scavenges seat 7 and scores, the innkeeper invites the hangman (seat 4). The good seats are
   * 7, 8 and 9: the hangman's target is one of them.
   */
  private String marksGame() throws Exception {
    String game = create(9, "\"WOLF\": 1, \"PIPER\": 1, \"GAMBLER\": 1, \"HANGMAN\": 1, \"VULTURE\": 1, \"INNKEEPER\": 1, \"FARMER\": 3");
    fixRoles(game, Role.WOLF, Role.PIPER, Role.GAMBLER, Role.HANGMAN, Role.VULTURE, Role.INNKEEPER,
        Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> n = table(game);
    step(game, actions(
            act(n.get(0), "MAUL", n.get(6)),
            act(n.get(1), "CHARM", n.get(2)),
            act(n.get(1), "CHARM", n.get(7)),
            act(n.get(2), "BET", n.get(5)),
            act(n.get(4), "SCAVENGE", n.get(6)),
            act(n.get(5), "INVITE", n.get(3))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    return game;
  }

  @Test
  void marksPerViewer_andPointsNeeded() throws Exception {
    String game = marksGame();
    List<String> n = table(game);
    Map<String, Object> all = marks(MASTER, game);
    // the hunted mark comes first, and its target is one of the good seats
    String hunted = keys(all).get(0);
    assertThat(hunted).startsWith("HUNTED|" + n.get(3) + "|");
    assertThat(hunted.split("\\|")[2]).isIn(n.get(6), n.get(7), n.get(8));
    String charmed = "CHARMED|" + n.get(1) + "|" + n.get(2) + "|1";
    String charmedToo = "CHARMED|" + n.get(1) + "|" + n.get(7) + "|1";
    String bet = "BET|" + n.get(2) + "|" + n.get(5) + "|1";
    String point = "POINT|" + n.get(4) + "|" + n.get(6) + "|1";
    String invited = "INVITED|" + n.get(5) + "|" + n.get(3) + "|1";

    // the master sees every mark (six), and the points needed of the vulture (nine seats: 3)
    assertThat(keys(all)).hasSize(6);
    assertThat(keys(all)).containsExactlyInAnyOrder(hunted, charmed, charmedToo, bet, point, invited);
    assertThat(all.get("pointsNeeded")).isEqualTo(3);

    // the piper sees his two charms, with his name
    assertThat(keys(marks(n.get(1), game))).containsExactlyInAnyOrder(charmed, charmedToo);
    assertThat(marks(n.get(1), game).get("pointsNeeded")).isNull();

    // a charmed player sees the charm without its owner; the charmed gambler also sees his own bet
    assertThat(keys(marks(n.get(2), game))).containsExactlyInAnyOrder("CHARMED|null|" + n.get(2) + "|1", bet);
    assertThat(keys(marks(n.get(7), game))).containsExactly("CHARMED|null|" + n.get(7) + "|1");

    // a stranger (the wolf) and an anonymous passer-by see nothing
    assertThat(keys(marks(n.get(0), game))).isEmpty();
    assertThat(marks(n.get(0), game).get("pointsNeeded")).isNull();
    assertThat(keys(marks(null, game))).isEmpty();
    assertThat(marks(null, game).get("pointsNeeded")).isNull();

    // the vulture sees its point and the points needed
    assertThat(keys(marks(n.get(4), game))).containsExactly(point);
    assertThat(marks(n.get(4), game).get("pointsNeeded")).isEqualTo(3);

    // the hangman sees his mark and the invitation to him (the innkeeper's owner name is shown)
    assertThat(keys(marks(n.get(3), game))).containsExactlyInAnyOrder(hunted, invited);

    // the innkeeper sees the invitation he sent
    assertThat(keys(marks(n.get(5), game))).containsExactly(invited);

    // after the end everybody sees everything, even anonymous
    command(MASTER, game, "END_GAME").andExpect(status().isOk());
    assertThat(keys(marks(null, game))).hasSize(6);
    assertThat(marks(null, game).get("pointsNeeded")).isEqualTo(3);
  }

  @Test
  void hangmanKnowsHisTargetFromTheStart_andNobodyElseDoes() throws Exception {
    // nine seats, no action sent yet: the first night is open
    String game = create(9, "\"WOLF\": 1, \"PIPER\": 1, \"GAMBLER\": 1, \"HANGMAN\": 1, \"VULTURE\": 1, \"INNKEEPER\": 1, \"FARMER\": 3");
    fixRoles(game, Role.WOLF, Role.PIPER, Role.GAMBLER, Role.HANGMAN, Role.VULTURE, Role.INNKEEPER,
        Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> n = table(game);

    // the hangman sees his mark in round 1, before any action
    List<String> hangman = keys(marks(n.get(3), game));
    assertThat(hangman).hasSize(1);
    assertThat(hangman.get(0)).startsWith("HUNTED|" + n.get(3) + "|");
    assertThat(hangman.get(0).split("\\|")[2]).isIn(n.get(6), n.get(7), n.get(8));
    assertThat(hangman.get(0)).endsWith("|1");

    // the master sees it too
    assertThat(keys(marks(MASTER, game))).containsExactly(hangman.get(0));

    // nobody else, anonymous included, sees a hunted mark
    for (int seat : List.of(0, 1, 2, 4, 5, 6)) {
      assertThat(keys(marks(n.get(seat), game))).noneMatch(k -> k.startsWith("HUNTED"));
    }
    assertThat(keys(marks(null, game))).noneMatch(k -> k.startsWith("HUNTED"));
  }

  @Test
  void rewindingTheNightRemovesItsMarks_exceptTheHunted() throws Exception {
    String game = marksGame();
    List<String> n = table(game);
    String hunted = keys(marks(MASTER, game)).stream().filter(k -> k.startsWith("HUNTED")).findFirst().orElseThrow();

    // back to the start of the night: the log rows are gone; the hunted mark stays (chosen at the start of the game)
    command(MASTER, game, "PREVIOUS_PHASE").andExpect(status().isOk())
        .andExpect(jsonPath("$.phase").value("NIGHT"));
    assertThat(keys(marks(MASTER, game))).containsExactly(hunted);
    assertThat(keys(marks(n.get(1), game))).isEmpty();
    assertThat(rows(MASTER, game)).isEmpty();
  }

  // the count of the options, and the MASTER_FREE confirmation

  @Test
  void masterFree_twoTargetsAreOneConfirmation_wrongCountIs400_andASecondOneIs409() throws Exception {
    String game = createMasterFree("\"WOLF\": 1, \"FERRYMAN\": 1, \"HARLOT\": 1, \"FARMER\": 4");
    fixRoles(game, Role.WOLF, Role.FERRYMAN, Role.HARLOT, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> n = table(game);

    // the ferryman's options say he sends two targets
    List<Integer> counts = JsonPath.read(optionsOf(n.get(1), game), "$.actions[?(@.type == 'SWAP')].count");
    assertThat(counts).containsExactly(2);

    // one target is not enough: 400, and nothing is saved
    play(n.get(1), game, actions(act(n.get(1), "SWAP", n.get(3)))).andExpect(status().isBadRequest());
    // the two targets are one confirmation, then the same again is 409
    play(n.get(1), game, actions(act(n.get(1), "SWAP", n.get(3)), act(n.get(1), "SWAP", n.get(4))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    play(n.get(1), game, actions(act(n.get(1), "SWAP", n.get(3)), act(n.get(1), "SWAP", n.get(4))))
        .andExpect(status().isConflict());

    // the harlot stays home: VISIT with no target is a valid confirmation
    play(n.get(2), game, actions(act(n.get(2), "VISIT", null))).andExpect(status().isOk());

    sleepers(game);
    // the wolf's maul is the last confirmation: it lands on seat 5 (the swap of seats 4 and 5)
    play(n.get(0), game, actions(act(n.get(0), "MAUL", n.get(3))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"))
        .andExpect(jsonPath("$.deaths", org.hamcrest.Matchers.contains(n.get(4))));
  }
}
