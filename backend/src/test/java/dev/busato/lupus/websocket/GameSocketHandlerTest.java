package dev.busato.lupus.websocket;

import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.PendingAction;
import dev.busato.lupus.model.Player;
import dev.busato.lupus.repository.GameRepository;
import dev.busato.lupus.repository.PendingActionRepository;
import dev.busato.lupus.security.PlayerPrincipal;
import dev.busato.lupus.service.GameUpdatedEvent;
import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GameSocketHandlerTest {

  private static final String UPDATE = "{\"type\":\"update\"}";
  private static final String DRAFT = "{\"type\":\"votes\",\"votes\":{\"alice\":\"bob\",\"carl\":null}}";
  private static final String DRAFT_FROM_MASTER =
      "{\"type\":\"votes\",\"votes\":{\"alice\":\"bob\",\"carl\":null},\"extra\":1,\"other\":{\"x\":2}}";

  @Mock private GameRepository gameRepository;
  @Mock private PendingActionRepository pendingActions;

  private final ObjectMapper mapper = new ObjectMapper();
  private GameSocketHandler handler;

  @BeforeEach
  void setUp() {
    handler = new GameSocketHandler(gameRepository, pendingActions, mapper);
  }

  // ---------- helpers ----------

  private static Game game(String publicId, GamePhase phase, GameSubPhase subphase, Set<GameSetting> settings) {
    Player master = Player.builder().id(UUID.randomUUID()).username("master").email("master@example.test").build();
    Set<GameSetting> enabled = EnumSet.noneOf(GameSetting.class);
    enabled.addAll(settings);
    return Game.builder()
        .publicId(publicId)
        .master(master)
        .phase(phase)
        .subphase(subphase)
        .settings(enabled)
        .build();
  }

  private static Game masterFreeGame(String publicId, GamePhase phase, GameSubPhase subphase) {
    return game(publicId, phase, subphase, EnumSet.of(GameSetting.MASTER_FREE));
  }

  private static Game voteGame(String publicId, GameSubPhase subphase) {
    return game(publicId, GamePhase.DAY, subphase, EnumSet.noneOf(GameSetting.class));
  }

  /** Makes the repository return the game for its publicId. */
  private void stub(Game game) {
    when(gameRepository.findForSocket(game.getPublicId())).thenReturn(Optional.of(game));
  }

  private static Authentication loggedAs(UUID id) {
    return new UsernamePasswordAuthenticationToken(new PlayerPrincipal(id, "user", "hash"), null, List.of());
  }

  /** A mocked socket for the room {@code publicId}; {@code auth} null = anonymous. */
  private static WebSocketSession session(String id, String publicId, Authentication auth) {
    WebSocketSession s = mock(WebSocketSession.class);
    when(s.getId()).thenReturn(id);
    when(s.getUri()).thenReturn(URI.create("/gameWS/" + publicId));
    when(s.isOpen()).thenReturn(true);
    if (auth != null) {
      when(s.getPrincipal()).thenReturn(auth);
    }
    return s;
  }

  private void connect(WebSocketSession s) throws Exception {
    handler.afterConnectionEstablished(s);
  }

  /** Payloads sent to the session, parsed as JSON, in the order they were sent. */
  private List<JsonNode> received(WebSocketSession s) throws IOException {
    ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
    verify(s, atLeast(0)).sendMessage(captor.capture());
    return captor.getAllValues().stream().map(m -> mapper.readTree(m.getPayload())).toList();
  }

  private JsonNode json(String text) {
    return mapper.readTree(text);
  }

  private static GamePlayer player(String username) {
    return GamePlayer.builder().player(Player.builder().id(UUID.randomUUID()).username(username).build()).build();
  }

  /** Confirmed MASTER_FREE votes: alice -> bob, carl -> nobody. */
  private void stubConfirmedVotes(Game game, GameSubPhase subphase) {
    PendingAction alice = PendingAction.builder().sender(player("alice")).target(player("bob")).build();
    PendingAction carl = PendingAction.builder().sender(player("carl")).target(null).build();
    when(pendingActions.findVotes(any(), anyInt(), eq(subphase))).thenReturn(List.of(alice, carl));
  }

  /**
   * The message is ignored: nobody in the room gets anything, and the sender stays connected.
   * Sessions are connected first, then their connect messages are cleared.
   */
  private void assertIgnored(Game game, Authentication senderAuth, String payload) throws Exception {
    stub(game);
    WebSocketSession sender = session("sender", game.getPublicId(), senderAuth);
    WebSocketSession other = session("other", game.getPublicId(), loggedAs(UUID.randomUUID()));
    connect(sender);
    connect(other);
    clearInvocations(sender, other);

    handler.handleTextMessage(sender, new TextMessage(payload));

    verify(sender, never()).sendMessage(any());
    verify(other, never()).sendMessage(any());
    verify(sender, never()).close(any());
  }

  // ---------- 1. connect to an unknown game ----------

  @Test
  void connect_unknownGame_closesWithNotAcceptable() throws Exception {
    when(gameRepository.findForSocket("nope")).thenReturn(Optional.empty());
    WebSocketSession s = session("x", "nope", null);

    connect(s);

    verify(s).close(CloseStatus.NOT_ACCEPTABLE);
    verify(s, never()).sendMessage(any());
  }

  @Test
  void connect_unknownGame_isNotInAnyRoom() throws Exception {
    when(gameRepository.findForSocket("nope")).thenReturn(Optional.empty());
    WebSocketSession s = session("x", "nope", null);
    connect(s);

    handler.onGameUpdated(new GameUpdatedEvent("nope"));

    verify(s, never()).sendMessage(any());
  }

  // ---------- 2. the master's draft ----------

  @ParameterizedTest
  @EnumSource(value = GameSubPhase.class, names = {"VOTE", "BALLOT_1", "BALLOT_2"})
  void masterDraft_inVoteSubphase_sentToWholeRoomWithoutExtraFields(GameSubPhase subphase) throws Exception {
    Game g = voteGame("g1", subphase);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    WebSocketSession player = session("p", "g1", loggedAs(UUID.randomUUID()));
    WebSocketSession anonymous = session("a", "g1", null);
    connect(master);
    connect(player);
    connect(anonymous);

    handler.handleTextMessage(master, new TextMessage(DRAFT_FROM_MASTER));

    for (WebSocketSession s : List.of(master, player, anonymous)) {
      assertEquals(List.of(json(DRAFT)), received(s));
    }
  }

  @Test
  void masterDraft_emptyVotes_sentToRoom() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    connect(master);

    handler.handleTextMessage(master, new TextMessage("{\"type\":\"votes\",\"votes\":{}}"));

    assertEquals(List.of(json("{\"type\":\"votes\",\"votes\":{}}")), received(master));
  }

  @Test
  void masterDraft_fiftyEntries_accepted() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    connect(master);

    handler.handleTextMessage(master, new TextMessage(votesPayload(50)));

    assertEquals(1, received(master).size());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{not json",
      "",
      "{\"type\":\"update\",\"votes\":{\"alice\":\"bob\"}}",
      "{\"votes\":{\"alice\":\"bob\"}}",
      "{\"type\":\"votes\",\"votes\":[\"alice\"]}",
      "{\"type\":\"votes\",\"votes\":\"alice\"}",
      "{\"type\":\"votes\",\"votes\":null}",
      "{\"type\":\"votes\",\"votes\":{\"alice\":1}}",
      "{\"type\":\"votes\",\"votes\":{\"alice\":{\"x\":\"y\"}}}"
  })
  void masterDraft_invalidOrWrongShape_ignored(String payload) throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    assertIgnored(g, loggedAs(g.getMaster().getId()), payload);
  }

  @Test
  void masterDraft_moreThanFiftyEntries_ignored() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    assertIgnored(g, loggedAs(g.getMaster().getId()), votesPayload(51));
  }

  @Test
  void masterDraft_anonymousSender_ignored() throws Exception {
    assertIgnored(voteGame("g1", GameSubPhase.VOTE), null, DRAFT);
  }

  @Test
  void masterDraft_loggedNonMaster_ignored() throws Exception {
    assertIgnored(voteGame("g1", GameSubPhase.VOTE), loggedAs(UUID.randomUUID()), DRAFT);
  }

  @Test
  void masterDraft_masterFreeGame_ignored() throws Exception {
    Game g = masterFreeGame("g1", GamePhase.DAY, GameSubPhase.VOTE);
    assertIgnored(g, loggedAs(g.getMaster().getId()), DRAFT);
  }

  @Test
  void masterDraft_nightPhase_ignored() throws Exception {
    Game g = game("g1", GamePhase.NIGHT, GameSubPhase.NIGHT, EnumSet.noneOf(GameSetting.class));
    assertIgnored(g, loggedAs(g.getMaster().getId()), DRAFT);
  }

  @Test
  void masterDraft_extraSubphase_ignored() throws Exception {
    Game g = voteGame("g1", GameSubPhase.EXTRA);
    assertIgnored(g, loggedAs(g.getMaster().getId()), DRAFT);
  }

  @Test
  void masterDraft_endedGame_ignored() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    g.setEndedAt(Instant.now());
    assertIgnored(g, loggedAs(g.getMaster().getId()), DRAFT);
  }

  // ---------- 4. late joiners ----------

  @Test
  void lateJoiner_sameRoundAndSubphase_receivesDraft() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    connect(master);
    handler.handleTextMessage(master, new TextMessage(DRAFT));

    WebSocketSession late = session("l", "g1", null);
    connect(late);

    assertEquals(List.of(json(DRAFT)), received(late));
  }

  @Test
  void lateJoiner_afterRoundChange_receivesNothing() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    connect(master);
    handler.handleTextMessage(master, new TextMessage(DRAFT));

    g.setRound(2);
    WebSocketSession late = session("l", "g1", null);
    connect(late);

    assertEquals(List.of(), received(late));
  }

  @ParameterizedTest
  @EnumSource(value = GameSubPhase.class, names = {"BALLOT_1", "BALLOT_2", "EXTRA", "NIGHT"})
  void lateJoiner_afterSubphaseChange_receivesNothing(GameSubPhase next) throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    connect(master);
    handler.handleTextMessage(master, new TextMessage(DRAFT));

    g.setSubphase(next);
    WebSocketSession late = session("l", "g1", null);
    connect(late);

    assertEquals(List.of(), received(late));
  }

  @Test
  void draft_lostWhenRoomEmpties() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    WebSocketSession other = session("o", "g1", null);
    connect(master);
    connect(other);
    handler.handleTextMessage(master, new TextMessage(DRAFT));

    handler.afterConnectionClosed(master, CloseStatus.NORMAL);
    handler.afterConnectionClosed(other, CloseStatus.NORMAL);

    WebSocketSession later = session("l", "g1", null);
    connect(later);
    assertEquals(List.of(), received(later));
  }

  // ---------- 5. rooms are separate ----------

  @Test
  void rooms_draftAndUpdateOfOneGameDoNotReachTheOther() throws Exception {
    Game a = voteGame("gameA", GameSubPhase.VOTE);
    Game b = voteGame("gameB", GameSubPhase.VOTE);
    stub(a);
    stub(b);
    WebSocketSession masterA = session("ma", "gameA", loggedAs(a.getMaster().getId()));
    WebSocketSession inA = session("ia", "gameA", null);
    WebSocketSession inB = session("ib", "gameB", null);
    connect(masterA);
    connect(inA);
    connect(inB);

    handler.handleTextMessage(masterA, new TextMessage(DRAFT));
    handler.onGameUpdated(new GameUpdatedEvent("gameA"));

    assertEquals(List.of(json(DRAFT), json(UPDATE)), received(inA));
    assertEquals(List.of(), received(inB));
  }

  // ---------- 6. MASTER_FREE votes (rule I) ----------

  @ParameterizedTest
  @EnumSource(value = GameSubPhase.class, names = {"VOTE", "BALLOT_1", "BALLOT_2"})
  void masterFree_updateInVoteSubphase_sendsUpdateThenVotes(GameSubPhase subphase) throws Exception {
    Game g = masterFreeGame("g1", GamePhase.DAY, subphase);
    stub(g);
    stubConfirmedVotes(g, subphase);
    WebSocketSession p1 = session("p1", "g1", loggedAs(UUID.randomUUID()));
    WebSocketSession p2 = session("p2", "g1", loggedAs(UUID.randomUUID()));
    connect(p1);
    connect(p2);
    clearInvocations(p1, p2);

    handler.onGameUpdated(new GameUpdatedEvent("g1"));

    String votes = "{\"type\":\"votes\",\"votes\":{\"alice\":\"bob\",\"carl\":null}}";
    assertEquals(List.of(json(UPDATE), json(votes)), received(p1));
    assertEquals(List.of(json(UPDATE), json(votes)), received(p2));
  }

  @Test
  void masterFree_playerConnectingDuringVote_receivesVotes() throws Exception {
    Game g = masterFreeGame("g1", GamePhase.DAY, GameSubPhase.VOTE);
    stub(g);
    stubConfirmedVotes(g, GameSubPhase.VOTE);

    WebSocketSession late = session("l", "g1", loggedAs(UUID.randomUUID()));
    connect(late);

    assertEquals(List.of(json("{\"type\":\"votes\",\"votes\":{\"alice\":\"bob\",\"carl\":null}}")), received(late));
  }

  @Test
  void masterFree_nightUpdate_onlyUpdate() throws Exception {
    Game g = masterFreeGame("g1", GamePhase.NIGHT, GameSubPhase.NIGHT);
    assertOnlyUpdateOnEvent(g);
  }

  @Test
  void masterFree_extraUpdate_onlyUpdate() throws Exception {
    Game g = masterFreeGame("g1", GamePhase.DAY, GameSubPhase.EXTRA);
    assertOnlyUpdateOnEvent(g);
  }

  @Test
  void masterFree_endedGameUpdate_onlyUpdate() throws Exception {
    Game g = masterFreeGame("g1", GamePhase.DAY, GameSubPhase.VOTE);
    g.setEndedAt(Instant.now());
    assertOnlyUpdateOnEvent(g);
  }

  private void assertOnlyUpdateOnEvent(Game g) throws Exception {
    stub(g);
    stubConfirmedVotes(g, g.getSubphase());
    WebSocketSession p1 = session("p1", g.getPublicId(), loggedAs(UUID.randomUUID()));
    connect(p1);
    clearInvocations(p1);

    handler.onGameUpdated(new GameUpdatedEvent(g.getPublicId()));

    assertEquals(List.of(json(UPDATE)), received(p1));
  }

  @Test
  void masterFree_playerVotesMessage_ignored() throws Exception {
    Game g = masterFreeGame("g1", GamePhase.DAY, GameSubPhase.VOTE);
    assertIgnored(g, loggedAs(UUID.randomUUID()), DRAFT);
  }

  // ---------- 7. update in a game with a master ----------

  @Test
  void update_gameWithMaster_onlyUpdateToRoom() throws Exception {
    Game g = voteGame("g1", GameSubPhase.VOTE);
    stub(g);
    WebSocketSession master = session("m", "g1", loggedAs(g.getMaster().getId()));
    WebSocketSession p = session("p", "g1", loggedAs(UUID.randomUUID()));
    connect(master);
    connect(p);

    handler.onGameUpdated(new GameUpdatedEvent("g1"));

    assertEquals(List.of(json(UPDATE)), received(master));
    assertEquals(List.of(json(UPDATE)), received(p));
  }

  // ---------- helpers for payload builders ----------

  /** A votes message with {@code n} entries (u0 -> x, u1 -> x, ...). */
  private static String votesPayload(int n) {
    return IntStream.range(0, n)
        .mapToObj(i -> "\"u" + i + "\":\"x\"")
        .collect(joining(",", "{\"type\":\"votes\",\"votes\":{", "}}"));
  }
}
