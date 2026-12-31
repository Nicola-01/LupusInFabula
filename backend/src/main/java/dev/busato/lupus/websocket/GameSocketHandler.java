package dev.busato.lupus.websocket;

import dev.busato.lupus.dto.ActionRequest;
import dev.busato.lupus.dto.LogEntryResponse;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.PendingAction;
import dev.busato.lupus.repository.GameRepository;
import dev.busato.lupus.repository.PendingActionRepository;
import dev.busato.lupus.security.PlayerPrincipal;
import dev.busato.lupus.service.GameUpdatedEvent;
import dev.busato.lupus.service.GameViewService;
import dev.busato.lupus.service.MasterFreeService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
 * after every update. The pack's attack draft is the one message that is not for the whole room: it goes
 * only to the other living pack members (see {@link #relayPack}). A MASTER_FREE player's unconfirmed vote is a
 * draft too, sent to the others, not to his own sessions (see {@link #relayVote}). The master's night or extra
 * draft is sent to each session filtered like the log (see {@link #relayActions}). The socket carries no other
 * game data: the clients reload with the GET endpoints.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GameSocketHandler extends TextWebSocketHandler {

  private static final String UPDATE = "{\"type\":\"update\"}";
  private static final int MAX_ROWS = 50;
  private static final Set<String> PACK_ATTACKS = Set.of("MAUL", "EXPLORE", "RAGE");
  private static final int SEND_TIME_LIMIT_MS = 5000;
  private static final int BUFFER_LIMIT_BYTES = 64 * 1024;
  private static final Set<GameSubPhase> VOTE_SUBPHASES = Set.of(GameSubPhase.VOTE, GameSubPhase.BALLOT_1, GameSubPhase.BALLOT_2);
  private static final Set<GameSubPhase> ACTION_SUBPHASES = Set.of(GameSubPhase.NIGHT, GameSubPhase.EXTRA);

  private final GameRepository gameRepository;
  private final PendingActionRepository pendingActions;
  private final MasterFreeService masterFree;
  private final GameViewService gameViews;
  private final ObjectMapper mapper;

  // shortcut: rooms in memory, one server only; with several instances use a broker (STOMP relay, Redis)
  private final Map<String, Set<WebSocketSession>> rooms = new ConcurrentHashMap<>();
  private final Map<String, VoteDraft> drafts = new ConcurrentHashMap<>();
  /** The master's last night or extra draft of each room: kept for a session that connects later. */
  private final Map<String, ActionDraft> actionDrafts = new ConcurrentHashMap<>();
  /** The last pack draft of each member, by publicId then player id: kept for a member who connects later. */
  private final Map<String, Map<UUID, StoredPack>> packDrafts = new ConcurrentHashMap<>();
  /** The last vote draft of each player, by publicId then player id: kept for a session that connects later. */
  private final Map<String, Map<UUID, StoredVote>> voteDrafts = new ConcurrentHashMap<>();

  /** The master's votes of one round and subphase, kept until the room empties. */
  private record VoteDraft(int round, GameSubPhase subphase, String json) {}

  /** Body of a {@code votes} message, as sent to the room. */
  private record VotesMessage(String type, Map<String, String> votes) {}

  /** The pack's draft as the client sent it, by username; a null field is kept (sent back as null). */
  private record PackDraft(String attack, String actor, List<String> targets) {}

  /** Body of a {@code pack} message, as sent to the other living members. The server builds it: the sender is never trusted. */
  private record PackMessage(String type, int round, String sender, PackDraft draft) {}

  /** A pack draft as sent, with its round, kept until the room empties. */
  private record StoredPack(int round, String json) {}

  /** The target of a {@code vote} message: a username, or null for no choice now. */
  private record VoteChoice(String target) {}

  /** Body of a {@code vote} message, as sent to the room. The server builds it: the sender is never trusted. */
  private record VoteMessage(String type, int round, GameSubPhase subphase, String sender, String target) {}

  /** A vote draft as sent, with its round and subphase, kept until the room empties. */
  private record StoredVote(int round, GameSubPhase subphase, String json) {}

  /** The master's night or extra rows as sent, with their round and subphase, kept until the room empties. */
  private record ActionDraft(int round, GameSubPhase subphase, List<ActionRequest> actions) {}

  /** Body of an {@code actions} message, as sent to one session: the rows that session may read. */
  private record ActionsMessage(String type, int round, GameSubPhase subphase, List<LogEntryResponse> logs) {}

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
    packDraftsOnConnect(publicId, game, safe);
    voteDraftsOnConnect(publicId, game, safe);
    actionDraftOnConnect(publicId, game, safe);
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

  /** A living pack member who connects gets the other members' drafts of this night, if they are still in the pack. */
  private void packDraftsOnConnect(String publicId, Game game, WebSocketSession session) {
    Map<UUID, StoredPack> stored = packDrafts.get(publicId);
    UUID me = loggedId(session);
    if (stored == null || me == null) {
      return;
    }
    Map<UUID, String> pack = masterFree.packTonight(game);
    if (!pack.containsKey(me)) {
      return;
    }
    stored.forEach((sender, draft) -> {
      if (!sender.equals(me) && pack.containsKey(sender) && draft.round() == game.getRound()) {
        send(session, draft.json());
      }
    });
  }

  /** A session that connects gets the vote drafts of the current round and subphase, except the player's own. */
  private void voteDraftsOnConnect(String publicId, Game game, WebSocketSession session) {
    Map<UUID, StoredVote> stored = voteDrafts.get(publicId);
    UUID me = loggedId(session);
    if (stored == null || game.getEndedAt() != null) {
      return;
    }
    stored.forEach((sender, draft) -> {
      if (!sender.equals(me) && draft.round() == game.getRound() && draft.subphase() == game.getSubphase()) {
        send(session, draft.json());
      }
    });
  }

  /** A session that connects gets the master's draft if it is of the current round and subphase, and the game is open. */
  private void actionDraftOnConnect(String publicId, Game game, WebSocketSession session) {
    ActionDraft draft = actionDrafts.get(publicId);
    if (draft != null && game.getEndedAt() == null && draft.round() == game.getRound() && draft.subphase() == game.getSubphase()) {
      sendActions(publicId, session, draft);
    }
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
      packDrafts.remove(id);
      voteDrafts.remove(id);
      actionDrafts.remove(id);
      return null;
    });
  }

  @Override
  protected void handleTextMessage(WebSocketSession session, TextMessage message) {
    String publicId = publicId(session);
    PackDraft draft = parsePack(message.getPayload());
    if (draft != null) {
      relayPack(publicId, session, draft);
      return;
    }
    VoteChoice choice = parseVote(message.getPayload());
    if (choice != null) {
      relayVote(publicId, session, choice.target());
      return;
    }
    List<ActionRequest> actions = parseActions(message.getPayload());
    if (actions != null) {
      relayActions(publicId, session, actions);
      return;
    }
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

  /**
   * A living pack member's draft, sent to the other living members of the pack only. Stored for the members who
   * connect later. The message is built here from the game, so the sender cannot forge it.
   */
  private void relayPack(String publicId, WebSocketSession session, PackDraft draft) {
    UUID me = loggedId(session);
    Game game = gameRepository.findForSocket(publicId).orElse(null);
    Map<UUID, String> pack = game == null ? Map.of() : masterFree.packTonight(game);
    if (me == null || !pack.containsKey(me)) {
      log.debug("Ignored pack draft from session {}: not a living pack member", session.getId());
      return;
    }
    String json = mapper.writeValueAsString(new PackMessage("pack", game.getRound(), pack.get(me), draft));
    packDrafts.computeIfAbsent(publicId, id -> new ConcurrentHashMap<>()).put(me, new StoredPack(game.getRound(), json));
    Set<WebSocketSession> room = rooms.get(publicId);
    if (room == null) {
      return;
    }
    for (WebSocketSession other : room) {
      UUID otherId = loggedId(other);
      if (otherId != null && !otherId.equals(me) && pack.containsKey(otherId)) {
        send(other, json);
      }
    }
  }

  /**
   * The master's night or extra rows, sent to each session of the room filtered like the log (an empty list clears
   * the arrows). Stored (his last draft replaces it) for the sessions that connect later. The round and the subphase
   * come from the game, not from the message.
   */
  private void relayActions(String publicId, WebSocketSession session, List<ActionRequest> actions) {
    Game game = gameRepository.findForSocket(publicId).orElse(null);
    if (game == null || !canSendActions(game, session)) {
      log.debug("Ignored actions draft from session {}", session.getId());
      return;
    }
    ActionDraft draft = new ActionDraft(game.getRound(), game.getSubphase(), actions);
    actionDrafts.put(publicId, draft);
    Set<WebSocketSession> room = rooms.get(publicId);
    if (room == null) {
      return;
    }
    for (WebSocketSession other : room) {
      sendActions(publicId, other, draft);
    }
  }

  /** One session's copy of the draft: only the rows that session may read in the log. */
  private void sendActions(String publicId, WebSocketSession session, ActionDraft draft) {
    // shortcut: the log is read once per open session at each pick, read it once for the room if rooms grow large
    List<LogEntryResponse> logs = gameViews.draftLog(loggedId(session), publicId, draft.round(), draft.subphase(), draft.actions());
    send(session, mapper.writeValueAsString(new ActionsMessage("actions", draft.round(), draft.subphase(), logs)));
  }

  /**
   * A MASTER_FREE player's unconfirmed vote, sent to the room except his own sessions. Stored (his last one replaces
   * it) for the sessions that connect later. The message is built here from the game, so the sender cannot forge it.
   */
  private void relayVote(String publicId, WebSocketSession session, String target) {
    UUID me = loggedId(session);
    Game game = gameRepository.findForSocket(publicId).orElse(null);
    Optional<String> voter = me == null || game == null ? Optional.empty() : masterFree.draftVoter(game, me, target);
    if (voter.isEmpty()) {
      log.debug("Ignored vote draft from session {}", session.getId());
      return;
    }
    String json = mapper.writeValueAsString(new VoteMessage("vote", game.getRound(), game.getSubphase(), voter.get(), target));
    voteDrafts.computeIfAbsent(publicId, id -> new ConcurrentHashMap<>()).put(me, new StoredVote(game.getRound(), game.getSubphase(), json));
    Set<WebSocketSession> room = rooms.get(publicId);
    if (room == null) {
      return;
    }
    for (WebSocketSession other : room) {
      if (!me.equals(loggedId(other))) {
        send(other, json);
      }
    }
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
      send(session, json);
    }
  }

  /** Sends one message to one session; a failing session is logged and skipped, the others still get it. */
  private static void send(WebSocketSession session, String json) {
    try {
      session.sendMessage(new TextMessage(json));
    } catch (IOException | RuntimeException e) {
      // RuntimeException: the decorator's SessionLimitExceededException (slow client) must not stop the others
      log.warn("Send to session {} failed: {}", session.getId(), e.getMessage());
    }
  }

  /**
   * The draft of a {@code pack} message, or null if the message is not one. Any field may be null or absent, except
   * that targets must be an array of at most two strings; an unknown attack is refused.
   */
  private PackDraft parsePack(String payload) {
    try {
      JsonNode root = mapper.readTree(payload);
      JsonNode draft = root.path("draft");
      if (!"pack".equals(root.path("type").asString()) || !draft.isObject()) return null;
      JsonNode attack = draft.path("attack");
      JsonNode actor = draft.path("actor");
      JsonNode targets = draft.path("targets");
      boolean attackOk = attack.isNull() || attack.isMissingNode() || (attack.isString() && PACK_ATTACKS.contains(attack.asString()));
      boolean actorOk = actor.isNull() || actor.isMissingNode() || actor.isString();
      if (!attackOk || !actorOk || !targets.isArray() || targets.size() > 2) return null;
      List<String> names = new ArrayList<>();
      for (JsonNode target : targets) {
        if (!target.isString()) return null;
        names.add(target.asString());
      }
      return new PackDraft(attack.isString() ? attack.asString() : null, actor.isString() ? actor.asString() : null, names);
    } catch (JacksonException e) {
      return null;
    }
  }

  /**
   * The target of a {@code vote} message, or null if the message is not one. The target must be a string or null
   * (no choice); a missing or other target makes it not a vote message, so it is ignored.
   */
  private VoteChoice parseVote(String payload) {
    try {
      JsonNode root = mapper.readTree(payload);
      JsonNode target = root.path("target");
      if (!"vote".equals(root.path("type").asString()) || !(target.isString() || target.isNull())) return null;
      return new VoteChoice(target.isNull() ? null : target.asString());
    } catch (JacksonException e) {
      return null;
    }
  }

  /**
   * The rows of an {@code actions} message (at most 50, each with an actor and a type; the target may be null), or
   * null if the message is not one.
   */
  private List<ActionRequest> parseActions(String payload) {
    try {
      JsonNode root = mapper.readTree(payload);
      JsonNode actions = root.path("actions");
      if (!"actions".equals(root.path("type").asString()) || !actions.isArray() || actions.size() > MAX_ROWS) {
        return null;
      }
      List<ActionRequest> result = new ArrayList<>();
      for (JsonNode node : actions) {
        ActionRequest action = mapper.treeToValue(node, ActionRequest.class);
        if (action == null || action.actor() == null || action.type() == null) return null;
        result.add(action);
      }
      return result;
    } catch (JacksonException e) {
      return null;
    }
  }

  /** The votes of a {@code votes} message (string or null values, at most 50), or null if the message is not one. */
  private Map<String, String> parseVotes(String payload) {
    try {
      JsonNode root = mapper.readTree(payload);
      JsonNode votes = root.path("votes");
      if (!"votes".equals(root.path("type").asString()) || !votes.isObject() || votes.size() > MAX_ROWS) {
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

  /** Only the master of a game without MASTER_FREE, while he fills the night or the extra step. */
  private boolean canSendActions(Game game, WebSocketSession session) {
    return game.getEndedAt() == null
        && !game.getSettings().contains(GameSetting.MASTER_FREE)
        && ACTION_SUBPHASES.contains(game.getSubphase())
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
    UUID me = loggedId(session);
    return me != null && game.getMaster().getId().equals(me);
  }

  /** The player id of the logged user of the handshake (cookie session), or null for an anonymous socket. */
  private static UUID loggedId(WebSocketSession session) {
    return session.getPrincipal() instanceof Authentication auth && auth.getPrincipal() instanceof PlayerPrincipal me
        ? me.id()
        : null;
  }

  /** Last segment of the URI: {@code /gameWS/{publicId}}. */
  private static String publicId(WebSocketSession session) {
    String path = session.getUri().getPath();
    return path.substring(path.lastIndexOf('/') + 1);
  }
}
