package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import jakarta.persistence.EntityManager;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.Comparator;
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
 * Setting TIE_WOLVES_WIN (BALLOT_2 tie): with the setting the wolves win, without it a tied player goes to the stake.
 * Seven seats: F1 is mauled, the first vote sends the wolf and F3 to the ballots, ballot 1 and ballot 2 both tie
 * 2-2 between them (seer, F2, F4, F5 vote). Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TieWolvesWinFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "tw-master";

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= 7; i++) signup("tw-p" + i);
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

  /** The master creates a game with seven players (tw-p1..tw-p7) and the given settings; returns its publicId. */
  private String create(String settings) throws Exception {
    String names = "\"tw-p1\", \"tw-p2\", \"tw-p3\", \"tw-p4\", \"tw-p5\", \"tw-p6\", \"tw-p7\"";
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(MASTER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"players\": [" + names + "], \"roles\": {\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5},"
                    + " \"settings\": [" + settings + "]}"))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
    entityManager.clear();
    return result.getResponse().getHeader("Location").substring("/village/".length());
  }

  private ResultActions step(String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(MASTER))
        .contentType(MediaType.APPLICATION_JSON).content(body));
  }

  /** The seats in seat order, with the roles fixed by the test (the roles are dealt at random otherwise). */
  private void fixRoles(String publicId, Role... bySeat) {
    Game game = gameRepository.findByPublicId(publicId).orElseThrow();
    for (GamePlayer gp : gamePlayerRepository.findSeats(game)) gp.setRole(bySeat[gp.getSeat() - 1]);
    gamePlayerRepository.flush();
    entityManager.clear();
  }

  private List<String> seatUsers(String publicId) {
    Game game = gameRepository.findByPublicId(publicId).orElseThrow();
    return gamePlayerRepository.findSeats(game).stream()
        .sorted(Comparator.comparingInt(GamePlayer::getSeat))
        .map(gp -> gp.getPlayer().getUsername())
        .toList();
  }

  private static String action(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": \"%s\"}".formatted(actor, type, target);
  }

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
   * Plays up to the BALLOT_2 tie: night (seer checks the wolf, the wolf mauls F1), vote (F3 and the wolf go to the
   * ballots), ballot 1 (2-2 tie, both candidates go on). Returns {wolf, seer, F2, F3, F4, F5}.
   */
  private List<String> playToBallot2(String game) throws Exception {
    List<String> seats = seatUsers(game);
    String wolf = seats.get(0);
    String seer = seats.get(1);
    String f1 = seats.get(2);
    String f2 = seats.get(3);
    String f3 = seats.get(4);
    String f4 = seats.get(5);
    String f5 = seats.get(6);
    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", f1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deaths", contains(f1)));
    // vote: F1 (dead) and seer, F4, F5 vote the wolf; wolf and F2 vote F3; F3 votes F2 -> wolf and F3 to ballot 1
    step(game, votes(f1, wolf, seer, wolf, f4, wolf, f5, wolf, wolf, f3, f2, f3, f3, f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f3)));
    // ballot 1: seer and F4 vote the wolf, F2 and F5 vote F3 -> 2-2 tie, both go to ballot 2
    step(game, votes(seer, wolf, f4, wolf, f2, f3, f5, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_2"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(wolf, f3)));
    return List.of(wolf, seer, f1, f2, f3, f4, f5);
  }

  private void fixSeats(String game) {
    fixRoles(game, Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
  }

  /** (a) With TIE_WOLVES_WIN the tie at BALLOT_2 ends the game for the wolves, nobody goes to the stake. */
  @Test
  void tieInBallot2WithSettingWolvesWin() throws Exception {
    String game = create("\"TIE_WOLVES_WIN\"");
    fixSeats(game);
    List<String> p = playToBallot2(game);
    String wolf = p.get(0);
    String seer = p.get(1);
    String f2 = p.get(3);
    String f3 = p.get(4);
    String f4 = p.get(5);
    String f5 = p.get(6);

    // ballot 2: seer and F4 vote the wolf, F2 and F5 vote F3 -> 2-2 tie: the wolves win, nobody is eliminated
    step(game, votes(seer, wolf, f4, wolf, f2, f3, f5, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eliminated", nullValue()))
        .andExpect(jsonPath("$.deaths", empty()))
        .andExpect(jsonPath("$.winner").value("WOLVES"));

    assertThat(gameRepository.findByPublicId(game).orElseThrow().getEndedAt()).isNotNull();
    mockMvc.perform(get("/game/status/" + game).session(sessions.get(MASTER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.winner").value("WOLVES"))
        .andExpect(jsonPath("$.endedAt", notNullValue()));
  }

  /** (b) Without the setting the same tie sends one of the tied (the wolf or F3) to the stake, the game goes on by this rule. */
  @Test
  void tieInBallot2WithoutSettingGoesToStake() throws Exception {
    String game = create("");
    fixSeats(game);
    List<String> p = playToBallot2(game);
    String wolf = p.get(0);
    String seer = p.get(1);
    String f2 = p.get(3);
    String f3 = p.get(4);
    String f4 = p.get(5);
    String f5 = p.get(6);

    // the stake: EXTRA only if it ends the game (the wolf burnt), otherwise round 2 night at once (rule 51)
    ResultActions result = step(game, votes(seer, wolf, f4, wolf, f2, f3, f5, f3))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.eliminated", notNullValue()));
    MvcResult mvc = result.andReturn();
    String eliminated = JsonPath.read(mvc.getResponse().getContentAsString(), "$.eliminated");
    assertThat(eliminated).isIn(wolf, f3);
    assertThat(JsonPath.<List<String>>read(mvc.getResponse().getContentAsString(), "$.deaths"))
        .contains(eliminated);
    assertThat(gameRepository.findByPublicId(game).orElseThrow().getWinner()).isNotEqualTo(
        WinFaction.WOLVES);
  }
}
