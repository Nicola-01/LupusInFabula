package dev.busato.lupus.service;

import dev.busato.lupus.dto.ActionRequest;
import dev.busato.lupus.dto.ConfigurationResponse;
import dev.busato.lupus.dto.GamePlayerResponse;
import dev.busato.lupus.dto.GameStatusResponse;
import dev.busato.lupus.dto.LiveGameResponse;
import dev.busato.lupus.dto.LogEntryResponse;
import dev.busato.lupus.exceptions.GameNotFoundException;
import dev.busato.lupus.mappers.GameMapper;
import dev.busato.lupus.engine.DayResolver;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only views of a game: anyone (also anonymous) can ask, roles filtered per viewer (null = spectator). */
@Service
@RequiredArgsConstructor
public class GameViewService {

  private static final int MAX_LIVE = 50;

  private final GameRepository gameRepository;
  private final GamePlayerRepository gamePlayerRepository;
  private final GameActionRepository gameActionRepository;
  private final GameMapper gameMapper;

  @Transactional(readOnly = true)
  public GameStatusResponse status(String publicId) {
    return gameMapper.mapToStatus(game(publicId));
  }

  /**
   * The seats in order; each role is shown only if {@link RoleVisibility#canSee} allows the viewer (null = anonymous).
   * The anointed of today are public while the game runs (none after the end).
   */
  @Transactional(readOnly = true)
  public List<GamePlayerResponse> players(UUID viewerId, String publicId) {
    Game game = game(publicId);
    List<GamePlayer> seats = gamePlayerRepository.findSeats(game);
    GamePlayer viewer = viewerSeat(seats, viewerId);
    boolean all = RoleVisibility.seesAll(game, viewerId);
    Table table = GameTables.of(game, seats, gameActionRepository.findLog(game));
    Set<Integer> anointed = game.getEndedAt() == null ? DayResolver.anointedToday(table) : Set.of();
    return seats.stream()
        .map(seat -> gameMapper.mapToPlayer(
            seat, all || RoleVisibility.canSee(game, table, viewer, seat), anointed.contains(seat.getSeat())))
        .toList();
  }

  /**
   * The game log as the viewer may read it: everything for the master (with a master) or after the end; the others
   * see the day, their own night actions, the pack's, and the closed night's anointing (see {@link #publicLog}).
   * Replay order: round, then insertion.
   */
  @Transactional(readOnly = true)
  public List<LogEntryResponse> log(UUID viewerId, String publicId) {
    Game game = game(publicId);
    List<GamePlayer> seats = gamePlayerRepository.findSeats(game);
    List<GameAction> rows = gameActionRepository.findLog(game);
    return visibleLog(game, seats, GameTables.of(game, seats, rows), viewerId, rows, true);
  }

  /**
   * The master's unconfirmed actions of one step as the log rows the viewer would read: same filter as {@link #log}.
   * Nothing is saved; an unknown username drops its row. The step comes from the caller, not from the game read here:
   * if the night closes meanwhile, its actions must not become public day rows.
   */
  @Transactional(readOnly = true)
  public List<LogEntryResponse> draftLog(UUID viewerId, String publicId, int round, GameSubPhase subphase, List<ActionRequest> draft) {
    Game game = game(publicId);
    List<GamePlayer> seats = gamePlayerRepository.findSeats(game);
    Table table = GameTables.of(game, seats, gameActionRepository.findLog(game));
    Map<String, GamePlayer> bySeat = new HashMap<>();
    for (GamePlayer seat : seats) bySeat.put(seat.getPlayer().getUsername().toLowerCase(Locale.ROOT), seat);
    List<GameAction> rows = new ArrayList<>();
    for (ActionRequest action : draft) {
      GamePlayer actor = bySeat.get(action.actor().toLowerCase(Locale.ROOT));
      GamePlayer target = action.target() == null ? null : bySeat.get(action.target().toLowerCase(Locale.ROOT));
      if (actor == null || (action.target() != null && target == null)) continue;
      rows.add(GameAction.builder()
          .actor(actor)
          .target(target)
          .round(round)
          .phase(subphase == GameSubPhase.NIGHT ? GamePhase.NIGHT : GamePhase.DAY)
          .subphase(subphase)
          .type(action.type())
          .build());
    }
    return visibleLog(game, seats, table, viewerId, rows, false);
  }

  /**
   * The log rows of {@link #log} as one viewer may read them, given the table of the game. nightClosed = the night
   * is over (the draft is not): then its anointing is public.
   */
  private List<LogEntryResponse> visibleLog(
      Game game, List<GamePlayer> seats, Table table, UUID viewerId, List<GameAction> rows, boolean nightClosed) {
    Map<Integer, String> names = seats.stream().collect(Collectors.toMap(GamePlayer::getSeat, gp -> gp.getPlayer().getUsername()));
    boolean collective = GameSteps.collectiveMaul(game);
    if (RoleVisibility.seesAll(game, viewerId))
      return rows.stream()
          .map(row -> gameMapper.mapToLogEntry(row, true, true, actorsOf(row, table, names, collective, true)))
          .toList();
    GamePlayer viewer = viewerSeat(seats, viewerId);
    return publicLog(table, viewer, rows, names, collective, nightClosed);
  }

  /**
   * The day rows, the night rows the viewer may see, and (nightClosed) the night anointings, not blocked, to everybody.
   * The actor is shown for a day row unless it is the day plague, for a night row only to who sees the action: the
   * anointing hides its spreader, a blocked one anoints nobody and is not published.
   */
  private List<LogEntryResponse> publicLog(
      Table table, GamePlayer viewer, List<GameAction> rows, Map<Integer, String> names, boolean collective, boolean nightClosed) {
    return rows.stream()
        .filter(row -> row.getPhase() == GamePhase.DAY
            || RoleVisibility.seesNightAction(table, viewer, row.getActor())
            || (nightClosed && isAnointing(row)))
        .map(row -> {
          boolean showActor = row.getPhase() == GamePhase.DAY
              ? !isDayPlague(row)
              : RoleVisibility.seesNightAction(table, viewer, row.getActor());
          return gameMapper.mapToLogEntry(row, showActor, false, actorsOf(row, table, names, collective, showActor));
        })
        .toList();
  }

  /**
   * The usernames to show for a row: the pack alive at the start of that night for a collective MAUL, else the single
   * actor; empty when the actor is hidden.
   */
  private static List<String> actorsOf(GameAction row, Table table, Map<Integer, String> names, boolean collective, boolean showActor) {
    if (!showActor) return List.of();
    if (collective && row.getType() == ActionType.MAUL) {
      return table.packAt(row.getRound()).stream().map(s -> names.get(s.seat())).toList();
    }
    return List.of(row.getActor().getPlayer().getUsername());
  }

  private static boolean isDayPlague(GameAction row) {
    return row.getPhase() == GamePhase.DAY && row.getType() == ActionType.PLAGUE;
  }

  /** A night PLAGUE that was not blocked: the anointing, which is public once the night is closed. */
  private static boolean isAnointing(GameAction row) {
    return row.getPhase() == GamePhase.NIGHT && row.getType() == ActionType.PLAGUE && !row.isBlocked();
  }

  /** The seat of the viewer, null if he does not play (anonymous or master without a seat). */
  private static GamePlayer viewerSeat(List<GamePlayer> seats, UUID viewerId) {
    return seats.stream().filter(seat -> seat.getPlayer().getId().equals(viewerId)).findFirst().orElse(null);
  }

  @Transactional(readOnly = true)
  public ConfigurationResponse configuration(String publicId) {
    return gameMapper.mapToConfiguration(game(publicId));
  }

  /** The games not ended yet, newest first, at most {@value #MAX_LIVE}. */
  @Transactional(readOnly = true)
  public List<LiveGameResponse> live() {
    return gameRepository.findLive(Limit.of(MAX_LIVE)).stream().map(gameMapper::mapToLive).toList();
  }

  private Game game(String publicId) {
    return gameRepository
        .findByPublicId(publicId)
        .orElseThrow(() -> new GameNotFoundException(publicId));
  }
}
