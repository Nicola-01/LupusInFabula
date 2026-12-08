package dev.busato.lupus.controller;

import static org.hamcrest.Matchers.oneOf;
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
 * The subphase in the game status (expected-behavior.md section 7): it follows every step of the day and it is
 * public (an anonymous caller sees it), both in GET /game/status and in the answer of POST /game/status.
 * Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StatusSubphaseFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "ss-master";
  private static final int MAX_PLAYERS = 6;
  private static final String ROLES = "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= MAX_PLAYERS; i++) signup("ss-p" + i);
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

  /** The master creates a game with the six players ss-p1..ss-p6 (the master is not seated); returns its publicId. */
  private String create() throws Exception {
    String names = IntStream.rangeClosed(1, MAX_PLAYERS)
        .mapToObj(i -> "\"ss-p" + i + "\"")
        .collect(Collectors.joining(", "));
    String body = "{\"players\": [" + names + "], \"roles\": {" + ROLES + "}}";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(MASTER))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    // as in production: the following reads come from the database
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  /** The game with seat 1 wolf, seat 2 seer, seats 3..6 farmers (the roles are dealt at random otherwise). */
  private String setUpGame() throws Exception {
    String game = create();
    fixRoles(game, Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    return game;
  }

  /** Sets the role of every seat (bySeat[0] = seat 1). */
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

  /** POST /game/actions/{publicId} as the master (the master plays the night). */
  private ResultActions step(String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(MASTER))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** POST /game/status/{publicId} as the master, with the command. */
  private ResultActions command(String publicId, String command) throws Exception {
    return mockMvc.perform(post("/game/status/" + publicId).with(csrf()).session(sessions.get(MASTER))
        .contentType(MediaType.APPLICATION_JSON).content("{\"command\": \"%s\"}".formatted(command)));
  }

  /** GET /game/status/{publicId} with no session: the anonymous caller. */
  private ResultActions anonymousStatus(String publicId) throws Exception {
    return mockMvc.perform(get("/game/status/" + publicId)).andExpect(status().isOk());
  }

  /** One engine action as JSON. */
  private static String action(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": \"%s\"}".formatted(actor, type, target);
  }

  /** A body with the actions, given as already formatted items. */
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

  /**
   * A vote where every seat (dead too) votes for the target, except the pairs given as overrides:
   * voter1, target1, voter2, target2, ...
   */
  private String voteAll(String publicId, String target, String... overrides) {
    Map<String, String> except = new HashMap<>();
    for (int i = 0; i < overrides.length; i += 2) except.put(overrides[i], overrides[i + 1]);
    List<String> pairs = new ArrayList<>();
    for (String voter : table(publicId)) {
      pairs.add(voter);
      pairs.add(except.getOrDefault(voter, target));
    }
    return votes(pairs.toArray(String[]::new));
  }

  /** Night 1 (seer looks at the wolf, the wolf mauls seat 3), day vote, ballot 1 and ballot 2: ends in EXTRA. */
  /** Night 1, the day to ballot 2 and the stake of seat 4 (a plain stake: round 2 night follows at once). */
  private void playToTheStake(String game, List<String> s) throws Exception {
    String s1 = s.get(0);
    String s2 = s.get(1);
    String s3 = s.get(2);
    String s4 = s.get(3);
    String s5 = s.get(4);
    String s6 = s.get(5);
    step(game, actions(action(s2, "INVESTIGATE", s1), action(s1, "MAUL", s3))).andExpect(status().isOk());
    step(game, voteAll(game, s1, s1, s4, s5, s6)).andExpect(status().isOk());
    step(game, votes(s2, s1, s5, s4)).andExpect(status().isOk());
    step(game, votes(s2, s4, s5, s4, s6, s4)).andExpect(status().isOk());
  }

  @Test
  void subphaseFollowsEveryStepAndIsPublic() throws Exception {
    String game = setUpGame();
    List<String> s = table(game);
    String s1 = s.get(0);
    String s2 = s.get(1);
    String s3 = s.get(2);
    String s4 = s.get(3);
    String s5 = s.get(4);
    String s6 = s.get(5);

    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("NIGHT"));

    // night 1: the seer looks at the wolf, the wolf mauls seat 3
    step(game, actions(action(s2, "INVESTIGATE", s1), action(s1, "MAUL", s3)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("VOTE"));

    // day vote: everyone (dead seat 3 too) votes seat 1, except seat 1 -> seat 4 and seat 5 -> seat 6:
    // candidates seat 1 (4 votes), seat 4 and seat 6 (1 vote each) -> ballot 1
    step(game, voteAll(game, s1, s1, s4, s5, s6))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"));
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("BALLOT_1"));

    // ballot 1: seat 2 -> seat 1, seat 5 -> seat 4 -> tie between seat 1 and seat 4 -> ballot 2
    step(game, votes(s2, s1, s5, s4))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_2"));
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("BALLOT_2"));

    // ballot 2: seats 2, 5, 6 vote seat 4 -> burnt; a plain stake, so the game goes straight to round 2 night
    step(game, votes(s2, s4, s5, s4, s6, s4))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("NIGHT"));
  }

  @Test
  void postStatusResponseHasTheSubphase() throws Exception {
    String game = setUpGame();
    List<String> s = table(game);
    playToTheStake(game, s);
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("NIGHT"));

    // the rewind answers the new subphase, and a visitor sees the same
    command(game, "PREVIOUS_SUBPHASE")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_2"));
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value("BALLOT_2"));

    // the end: no winner, the subphase is one of the five and the anonymous view has the same one
    MvcResult ended = command(game, "END_GAME")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase", oneOf("NIGHT", "VOTE", "BALLOT_1", "BALLOT_2", "EXTRA")))
        .andExpect(jsonPath("$.winner").value("DRAW"))
        .andReturn();
    String subphase = JsonPath.read(ended.getResponse().getContentAsString(), "$.subphase");
    anonymousStatus(game).andExpect(jsonPath("$.subphase").value(subphase));
  }
}
