package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * MASTER_FREE with requests sent at the same instant. Not {@code @Transactional}: every request runs in its own
 * transaction and commits, so the requests really race on the game. All night confirmations together must
 * resolve the night (the game moves to VOTE); then all votes together must move the day on. Each user name
 * starts with a random tag, and {@link #cleanUp()} deletes that tag's rows at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MasterFreeConcurrencyFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final int SEATS = 6;

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private JdbcTemplate jdbcTemplate;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();
  private String tag;

  @BeforeEach
  void setUp() throws Exception {
    tag = "cc" + UUID.randomUUID().toString().substring(0, 8);
    for (int i = 0; i < SEATS; i++) signup(user(i));
  }

  /** Deletes the rows of this test's users and their games, children first. */
  @AfterEach
  void cleanUp() {
    String games = "SELECT id FROM game WHERE master_id IN (SELECT id FROM player WHERE username LIKE ?)";
    String pattern = tag + "%";
    jdbcTemplate.update("DELETE FROM pending_action WHERE game_id IN (" + games + ")", pattern);
    jdbcTemplate.update("DELETE FROM game_action WHERE game_id IN (" + games + ")", pattern);
    jdbcTemplate.update("DELETE FROM game_player WHERE game_id IN (" + games + ")", pattern);
    jdbcTemplate.update("DELETE FROM game_setting WHERE game_id IN (" + games + ")", pattern);
    jdbcTemplate.update("DELETE FROM game_role WHERE game_id IN (" + games + ")", pattern);
    jdbcTemplate.update("DELETE FROM game WHERE master_id IN (SELECT id FROM player WHERE username LIKE ?)", pattern);
    jdbcTemplate.update("DELETE FROM player WHERE username LIKE ?", pattern);
  }

  private String user(int i) {
    return tag + "u" + i;
  }

  private void signup(String username) throws Exception {
    MvcResult result =
        mockMvc
            .perform(post("/signup").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\": \"%s\", \"email\": \"%s@test.it\", \"password\": \"%s\"}"
                    .formatted(username, username, PASSWORD)))
            .andExpect(status().isCreated())
            .andReturn();
    sessions.put(username, (MockHttpSession) result.getRequest().getSession(false));
  }

  /** A MASTER_FREE game with WOLF 1, SEER 1, FARMER 4; user 0 is the master and has a seat too. */
  private String createGame() throws Exception {
    String players = IntStream.range(0, SEATS).mapToObj(i -> "\"" + user(i) + "\"").collect(Collectors.joining(", "));
    String body = "{\"players\": [" + players + "], \"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4}, "
        + "\"settings\": [\"MASTER_FREE\"]}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(user(0)))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** One request: the user who sends it, and the JSON body. */
  private record Shot(String user, String body) {}

  private static String act(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": %s}"
        .formatted(actor, type, target == null ? "null" : "\"" + target + "\"");
  }

  private static String vote(String voter, String target) {
    return "{\"votes\": [{\"voter\": \"%s\", \"target\": \"%s\"}]}".formatted(voter, target);
  }

  @Test
  void allNightConfirmationsTogether_resolveTheNight_andAllVotesTogether_moveTheDayOn() throws Exception {
    String game = createGame();
    List<GamePlayer> seats = seats(game);
    String wolf = usersWithRole(seats, Role.WOLF).get(0);
    String seer = usersWithRole(seats, Role.SEER).get(0);
    List<String> farmers = usersWithRole(seats, Role.FARMER);
    String victim = farmers.get(0);

    // night 1: the seer looks at the wolf, the wolf mauls farmer 0, every farmer sleeps; all at the same instant
    List<Shot> night = new ArrayList<>();
    night.add(new Shot(seer, "{\"actions\": [" + act(seer, "INVESTIGATE", wolf) + "]}"));
    night.add(new Shot(wolf, "{\"actions\": [" + act(wolf, "MAUL", victim) + "]}"));
    for (String farmer : farmers) {
      night.add(new Shot(farmer, "{\"actions\": [" + act(farmer, "SLEEP", null) + "]}"));
    }
    assertThat(sendTogether(game, night)).containsOnly(200);
    assertThat(subphase(game)).isEqualTo("VOTE");

    // day 1: every seat votes, the dead farmer too. Three votes for the wolf, three for the seer: a tie, so ballot 1
    List<Shot> votes = new ArrayList<>();
    votes.add(new Shot(wolf, vote(wolf, seer)));
    votes.add(new Shot(seer, vote(seer, wolf)));
    votes.add(new Shot(farmers.get(0), vote(farmers.get(0), wolf)));
    votes.add(new Shot(farmers.get(1), vote(farmers.get(1), wolf)));
    votes.add(new Shot(farmers.get(2), vote(farmers.get(2), seer)));
    votes.add(new Shot(farmers.get(3), vote(farmers.get(3), seer)));
    assertThat(sendTogether(game, votes)).containsOnly(200);
    assertThat(subphase(game)).isEqualTo("BALLOT_1");
  }

  /** The seats, read in their own transaction (the test is not transactional). */
  private List<GamePlayer> seats(String publicId) {
    return new TransactionTemplate(transactionManager).execute(status -> {
      Game game = gameRepository.findByPublicId(publicId).orElseThrow();
      List<GamePlayer> found = gamePlayerRepository.findSeats(game);
      found.forEach(gp -> gp.getPlayer().getUsername());
      return found;
    });
  }

  private static List<String> usersWithRole(List<GamePlayer> seats, Role role) {
    return seats.stream()
        .filter(seat -> seat.getRole() == role)
        .map(seat -> seat.getPlayer().getUsername())
        .toList();
  }

  /** The subphase as the master sees it. */
  private String subphase(String game) throws Exception {
    String json = mockMvc.perform(get("/game/actions/" + game).session(sessions.get(user(0))))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
    return JsonPath.read(json, "$.subphase");
  }

  /** Sends every request from its own thread, all released by one latch; returns the HTTP status of each. */
  private List<Integer> sendTogether(String game, List<Shot> shots) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(shots.size());
    CountDownLatch start = new CountDownLatch(1);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (Shot shot : shots) {
        results.add(pool.submit(() -> {
          start.await();
          return mockMvc
              .perform(post("/game/actions/" + game).with(csrf()).session(sessions.get(shot.user()))
                  .contentType(MediaType.APPLICATION_JSON).content(shot.body()))
              .andReturn()
              .getResponse()
              .getStatus();
        }));
      }
      start.countDown();
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> result : results) statuses.add(result.get());
      return statuses;
    } finally {
      pool.shutdownNow();
    }
  }
}
