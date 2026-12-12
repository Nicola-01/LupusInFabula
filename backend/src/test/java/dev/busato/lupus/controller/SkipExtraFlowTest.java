package dev.busato.lupus.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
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
 * Rule 51 with the master: after the stake, EXTRA is skipped when nothing can happen in it (no Sam to take
 * revenge, no living anointed to report). A plain stake goes straight to the next night; a dead Sam or a living
 * anointed keeps the day in EXTRA until the master closes it. Each test runs in a transaction rolled back at the end.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SkipExtraFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final String MASTER = "sx-master";
  private static final int MAX_PLAYERS = 6;

  @Autowired private MockMvc mockMvc;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private EntityManager entityManager;

  private final Map<String, MockHttpSession> sessions = new HashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    signup(MASTER);
    for (int i = 1; i <= MAX_PLAYERS; i++) signup("sx-p" + i);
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

  /** Six seats sx-p1..sx-p6 with the given roles JSON; the roles are then fixed seat by seat. */
  private String create(String roles) throws Exception {
    String names = IntStream.rangeClosed(1, MAX_PLAYERS)
        .mapToObj(i -> "\"sx-p" + i + "\"")
        .collect(Collectors.joining(", "));
    MvcResult result =
        mockMvc
            .perform(post("/game/create").with(csrf()).session(sessions.get(MASTER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"players\": [" + names + "], \"roles\": {" + roles + "}}"))
            .andExpect(status().isCreated())
            .andReturn();
    gameRepository.flush();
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

  private boolean isDead(String publicId, String username) {
    return seats(publicId).stream()
        .filter(gp -> gp.getPlayer().getUsername().equals(username))
        .findFirst()
        .orElseThrow()
        .getDeathRound() != null;
  }

  /** POST /game/actions/{publicId} as the master. */
  private ResultActions step(String publicId, String body) throws Exception {
    return mockMvc.perform(post("/game/actions/" + publicId).with(csrf()).session(sessions.get(MASTER))
        .contentType(MediaType.APPLICATION_JSON).content(body));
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

  /** Every seat (dead too) votes for the target, except the overrides: voter1, target1, voter2, target2, ... */
  private String voteAll(String publicId, String target, String... overrides) {
    Map<String, String> except = new HashMap<>();
    for (int i = 0; i < overrides.length; i += 2) except.put(overrides[i], overrides[i + 1]);
    List<String> items = new ArrayList<>();
    for (String voter : table(publicId)) {
      items.add("{\"voter\": \"%s\", \"target\": \"%s\"}".formatted(voter, except.getOrDefault(voter, target)));
    }
    return "{\"votes\": [" + String.join(", ", items) + "]}";
  }

  /** (a) A plain stake (a farmer, no Sam, no anointed): the answer is already round 2's night, status too. */
  @Test
  void plainStakeGoesStraightToTheNextNight() throws Exception {
    String game = create("\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 4");
    fixRoles(game, Role.WOLF, Role.SEER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String wolf = s.get(0);
    String seer = s.get(1);
    String f2 = s.get(2);

    // night 1: the wolf mauls seat 4
    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", s.get(3))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1: everyone votes seat 3, seat 3 votes the wolf -> seat 3 and the wolf to ballot 1
    step(game, voteAll(game, f2, f2, wolf))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(f2, wolf)));

    // ballot 1: the alive non-candidates (seer, seats 5 and 6) vote seat 3 -> the stake is in this request
    step(game, votes(seer, f2, s.get(4), f2, s.get(5), f2))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.eliminated").value(f2))
        .andExpect(jsonPath("$.deaths", contains(f2)))
        .andExpect(jsonPath("$.winner", nullValue()));

    assertThat(isDead(game, f2)).isTrue();
    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get(MASTER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.phase").value("NIGHT"))
        .andExpect(jsonPath("$.subphase").value("NIGHT"))
        .andExpect(jsonPath("$.winner", nullValue()))
        .andExpect(jsonPath("$.endedAt", nullValue()));
    assertThat(state(game).getSubphase()).isEqualTo(GameSubPhase.NIGHT);
  }

  /** (b) A voted Sam: he dies, the day waits in EXTRA and REVENGE is offered; the master closes it with an empty request. */
  @Test
  void votedSamKeepsExtraWithRevenge() throws Exception {
    String game = create("\"WOLF\": 1, \"SEER\": 1, \"SAM\": 1, \"FARMER\": 3");
    fixRoles(game, Role.WOLF, Role.SEER, Role.SAM, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String wolf = s.get(0);
    String seer = s.get(1);
    String sam = s.get(2);

    // night 1: the wolf mauls seat 4
    step(game, actions(action(seer, "INVESTIGATE", wolf), action(wolf, "MAUL", s.get(3))))
        .andExpect(status().isOk());

    // day 1: everyone votes Sam, Sam votes seat 5 -> Sam and seat 5 to ballot 1
    step(game, voteAll(game, sam, sam, s.get(4)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(sam, s.get(4))));

    // ballot 1: the alive non-candidates (seer, wolf, seat 6) vote Sam -> Sam goes to the stake in this request
    step(game, votes(seer, sam, wolf, sam, s.get(5), sam))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(sam))
        .andExpect(jsonPath("$.deaths", contains(sam)))
        .andExpect(jsonPath("$.winner", nullValue()));
    assertThat(isDead(game, sam)).isTrue();

    mockMvc
        .perform(get("/game/status/" + game).session(sessions.get(MASTER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.phase").value("DAY"))
        .andExpect(jsonPath("$.subphase").value("EXTRA"));
    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get(MASTER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("REVENGE"))
        .andExpect(jsonPath("$.actions[0].actors", contains(sam)));

    // the master closes EXTRA with an empty request (no revenge): round 2 night
    step(game, "{\"actions\": []}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
  }

  /** (c) A living anointed player: the stake leaves EXTRA open for the plague report, and the anointed is offered. */
  @Test
  void livingAnointedKeepsExtraWithPlague() throws Exception {
    String game = create("\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 4");
    fixRoles(game, Role.WOLF, Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER);
    List<String> s = table(game);
    String wolf = s.get(0);
    String spreader = s.get(1);
    String anointed = s.get(2);
    String voted = s.get(3);

    // night 1: the spreader anoints seat 3 (alive after the night), the wolf mauls seat 6
    step(game, actions(action(spreader, "PLAGUE", anointed), action(wolf, "MAUL", s.get(5))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("VOTE"));

    // day 1: everyone votes seat 4, seat 4 votes seat 3 -> seat 4 and seat 3 to ballot 1
    step(game, voteAll(game, voted, voted, anointed))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("BALLOT_1"))
        .andExpect(jsonPath("$.candidates", containsInAnyOrder(voted, anointed)));

    // ballot 1: the alive non-candidates (wolf, spreader, seat 5) vote seat 4 -> the stake, the anointed stays alive
    step(game, votes(wolf, voted, spreader, voted, s.get(4), voted))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(1))
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.eliminated").value(voted))
        .andExpect(jsonPath("$.winner", nullValue()));
    assertThat(isDead(game, anointed)).isFalse();

    mockMvc
        .perform(get("/game/actions/" + game).session(sessions.get(MASTER)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.actions", hasSize(1)))
        .andExpect(jsonPath("$.actions[0].type").value("PLAGUE"))
        .andExpect(jsonPath("$.actions[0].targets", containsInAnyOrder(anointed)));

    // the plague kills the anointed now, and the empty request closes the day: round 2 night
    step(game, actions(action(spreader, "PLAGUE", anointed)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subphase").value("EXTRA"))
        .andExpect(jsonPath("$.deaths", contains(anointed)));
    step(game, "{\"actions\": []}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.round").value(2))
        .andExpect(jsonPath("$.subphase").value("NIGHT"));
  }
}
