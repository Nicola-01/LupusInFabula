package dev.busato.lupus.websocket;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.PendingAction;
import dev.busato.lupus.repository.GameRepository;
import dev.busato.lupus.repository.PendingActionRepository;
import dev.busato.lupus.security.PlayerPrincipal;
import dev.busato.lupus.service.GameUpdatedEvent;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Live game room: the open sessions of a publicId. Sends {@code update} after every change and relays the
 * master's vote draft. In MASTER_FREE the confirmed day votes are public: read from the database and sent
 * after every update. The socket carries no other game data: the clients reload with the GET endpoints.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GameSocketHandler extends TextWebSocketHandler {

  private static final String UPDATE = "{\"type\":\"update\"}";
  private static final int MAX_VOTES = 50;
  private static final int SEND_TIME_LIMIT_MS = 5000;
  private static final int BUFFER_LIMIT_BYTES = 64 * 1024;
  private static final Set<GameSubPhase> VOTE_SUBPHASES = Set.of(GameSubPhase.VOTE, GameSubPhase.BALLOT_1, GameSubPhase.BALLOT_2);

  private final GameRepository gameRepository;
  private final PendingActionRepository pendingActions;
  private final ObjectMapper mapper;

  // shortcut: rooms in memory, one server only; with several instances use a broker (STOMP relay, Redis)
  private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();
  private final Map<String, VoteDraft> drafts = new ConcurrentHashMap<>();

  /** The master's votes of one round and subphase, kept until the room empties. */
  private record VoteDraft(int round, GameSubPhase subphase, String json) {}

  /** Body of a {@code votes} message, as sent to the room. */
  private record VotesMessage(String type, Map<String, String> votes) {}

  @Override
  public void afterConnectionEstablished(WebSocketSession session) throws Exception {
    String publicId = publicId(session);
    Game game = gameRepository.findForSocket(publicId).orElse(null);
    if (game == null) {
      session.close(CloseStatus.NOT_ACCEPTABLE);
      return;
    }
    WebSocketSession safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_LIMIT_BYTES);
    rooms.compute(publicId, (id, room) -> {
      Set<WebSocketSession> set = room != null ? room : ConcurrentHashMap.newKeySet();
      set.add(safe);
      return set;
    });
    String votes = votesOnConnect(game);
    if (votes != null) {
      safe.sendMessage(new TextMessage(votes));
    }
  }

  /** What a new session gets at once: the MASTER_FREE votes, else the master's draft if it is still current. */
  private String votesOnConnect(Game game) {
    if (game.getSettings().contains(GameSetting.MASTER_FREE)) {
      return masterFreeVotes(game);
    }
    VoteDraft draft = drafts.get(game.getPublicId());
    boolean current = draft != null && draft.round() == game.getRound() && draft.subphase() == game.getSubphase();
    return current && game.getEndedAt() == null ? draft.json() : null;
  }

  @Override
  public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
    String publicId = publicId(session);
    rooms.computeIfPresent(publicId, (id, room) -> {
      room.removeIf(s -> s.getId().equals(session.getId()));
      if (!room.isEmpty()) {
        return room;
      }
      drafts.remove(id);
      return null;
    });
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) {
    String publicId = publicId(session);
    Map<String, String> votes = parseVotes(message.getPayload());
    Game game = votes == null ? null : gameRepository.findForSocket(publicId).orElse(null);
    if (game == null || !canSendVotes(game, session)) {
      log.debug("Ignored message from session {}", session.getId());
      return;
    }
    String json = mapper.writeValueAsString(new VotesMessage("votes", votes));
    drafts.put(publicId, new VoteDraft(game.getRound(), game.getSubphase(), json));
    broadcast(publicId, json);
  }

  /** A game update committed by GamePlayService: tells the room to reload, and in MASTER_FREE sends the votes so far. */
  @TransactionalEventListener(fallbackExecution = true)
  public void onGameUpdated(GameUpdatedEvent event) {
    broadcast(event.publicId(), UPDATE);
    if (rooms.containsKey(event.publicId())) {
      Game game = gameRepository.findForSocket(event.publicId()).orElse(null);
      String votes = game == null ? null : masterFreeVotes(game);
      if (votes != null) {
        broadcast(event.publicId(), votes);
      }
    }
  }

  /** The confirmed day votes of a MASTER_FREE game as a {@code votes} message; null if not MASTER_FREE or not open. */
  private String masterFreeVotes(Game game) {
    if (!game.getSettings().contains(GameSetting.MASTER_FREE) || !votesOpen(game)) {
      return null;
    }
    Map<String, String> votes = new LinkedHashMap<>();
    for (PendingAction vote : pendingActions.findVotes(game, game.getRound(), game.getSubphase())) {
      votes.put(vote.getSender().getPlayer().getUsername(),
          vote.getTarget() == null ? null : vote.getTarget().getPlayer().getUsername());
    }
    return mapper.writeValueAsString(new VotesMessage("votes", votes));
  }

  /** Sends the message to every open session of the room; a failing session is skipped. */
  void broadcast(String publicId, String json) {
    Set<WebSocketSession> room = rooms.get(publicId);
    if (room == null) {
      return;
    }
    for (WebSocketSession session : room) {
      try {
        session.sendMessage(new TextMessage(json));
      } catch (IOException | RuntimeException e) {
        // RuntimeException: the decorator's SessionLimitExceededException (slow client) must not stop the others
        log.warn("Send to session {} failed: {}", session.getId(), e.getMessage());
      }
    }
  }

  /** The votes of a {@code votes} message (string or null values, at most 50), or null if the message is not one. */
  private Map<String, String> parseVotes(String payload) {
    try {
      JsonNode root = mapper.readTree(payload);
      JsonNode votes = root.path("votes");
      if (!"votes".equals(root.path("type").asString()) || !votes.isObject() || votes.size() > MAX_VOTES) {
        return null;
      }
      Map<String, String> result = new LinkedHashMap<>();
      for (Map.Entry<String, JsonNode> vote : votes.properties()) {
        JsonNode value = vote.getValue();
        if (!value.isString() && !value.isNull()) {
          return null;
        }
        result.put(vote.getKey(), value.isNull() ? null : value.asString());
      }
      return result;
    } catch (JacksonException e) {
      return null;
    }
  }

  /** Only the master of a game without MASTER_FREE, while the day votes are open. */
  private boolean canSendVotes(Game game, WebSocketSession session) {
    return votesOpen(game)
        && !game.getSettings().contains(GameSetting.MASTER_FREE)
        && isMaster(game, session);
  }

  /** The game is running, in the day and in a vote subphase (VOTE, BALLOT_1, BALLOT_2). */
  private static boolean votesOpen(Game game) {
    return game.getEndedAt() == null
        && game.getPhase() == GamePhase.DAY
        && VOTE_SUBPHASES.contains(game.getSubphase());
  }

  /** The handshake carries the logged user (cookie session); anonymous sockets are never the master. */
  private boolean isMaster(Game game, WebSocketSession session) {
    return session.getPrincipal() instanceof Authentication auth
        && auth.getPrincipal() instanceof PlayerPrincipal me
        && game.getMaster().getId().equals(me.id());
  }

  /** Last segment of the URI: {@code /gameWS/{publicId}}. */
  private static String publicId(WebSocketSession session) {
    String path = session.getUri().getPath();
    return path.substring(path.lastIndexOf('/') + 1);
  }
}
