package dev.busato.lupus.service;

import dev.busato.lupus.dto.GameCommandRequest;
import dev.busato.lupus.dto.GameStatusResponse;
import dev.busato.lupus.exceptions.GameEndedException;
import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.mappers.GameMapper;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameCommand;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.WinFaction;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import dev.busato.lupus.repository.PendingActionRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The master's commands outside the play steps: end the game, go back, skip the first vote, move the timer.
 * Every command that succeeds publishes a {@link GameUpdatedEvent}.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class GameCommandService {

  private final GameRepository gameRepository;
  private final GamePlayerRepository gamePlayerRepository;
  private final GameActionRepository gameActionRepository;
  private final PendingActionRepository pendingActions;
  private final MasterFreeService masterFree;
  private final GameMapper gameMapper;
  private final ApplicationEventPublisher events;

  /** Applies the command and answers the new state of the game. */
  public GameStatusResponse command(String publicId, GameCommandRequest request) {
    Game game = GameTables.findForUpdate(gameRepository, publicId);
    apply(game, request);
    events.publishEvent(new GameUpdatedEvent(publicId));
    log.info("Game {}: command {}", publicId, request.command());
    return gameMapper.mapToStatus(game);
  }

  /** An ended game only accepts the two rewinds, which reopen it. */
  private void apply(Game game, GameCommandRequest request) {
    GameCommand command = request.command();
    if (game.getEndedAt() != null && !isRewind(command)) throw new GameEndedException();
    // confirmations not resolved yet belong to the step that is being undone or ended
    if (clearsPending(command)) pendingActions.deleteByGame(game);
    switch (command) {
      case END_GAME -> endGame(game);
      case PREVIOUS_PHASE -> rewindTo(game, previousPhaseTarget(game));
      case PREVIOUS_SUBPHASE -> rewindTo(game, previousSubphaseTarget(game));
      case SKIP_DAY -> skipDay(game);
      case TIMER_EXTEND -> extendTimer(game, request.minutes());
      case TIMER_EXPIRE -> expireTimer(game);
      case TIMEOUT -> timeout(game);
    }
  }

  private static boolean isRewind(GameCommand command) {
    return command == GameCommand.PREVIOUS_PHASE || command == GameCommand.PREVIOUS_SUBPHASE;
  }

  private static boolean clearsPending(GameCommand command) {
    return isRewind(command) || command == GameCommand.END_GAME || command == GameCommand.SKIP_DAY;
  }

  /** The timer ran out: only MASTER_FREE resolves the step itself; with a master, the master sends the step. */
  private void timeout(Game game) {
    if (!GameTables.isMasterFree(game)) throw new InvalidActionException("The master sends the step himself");
    masterFree.timeout(game);
  }

  /** The game ends as a draw, now. */
  private static void endGame(Game game) {
    game.setEndedAt(Instant.now());
    game.setWinner(WinFaction.DRAW);
    game.setDeadline(null);
  }

  /** Round 1 only, and only before anything is recorded in its vote: then round 2 starts with the night. */
  private void skipDay(Game game) {
    if (!canSkipDay(game)) {
      throw new InvalidActionException("Only the vote of the first day can be skipped, before anything happens in it");
    }
    game.setRound(2);
    game.setPhase(GamePhase.NIGHT);
    game.setSubphase(GameSubPhase.NIGHT);
    GameTimer.restart(game);
  }

  private boolean canSkipDay(Game game) {
    return game.getRound() == 1
        && game.getSubphase() == GameSubPhase.VOTE
        && !pointsWithRows(game).contains(new Point(1, GameSubPhase.VOTE));
  }

  private static void extendTimer(Game game, Integer minutes) {
    requireTimer(game);
    if (minutes == null) throw new InvalidActionException("Send the minutes to add to the timer");
    GameTimer.extend(game, minutes);
  }

  private static void expireTimer(Game game) {
    requireTimer(game);
    GameTimer.expire(game);
  }

  private static void requireTimer(Game game) {
    if (game.getDeadline() == null) throw new InvalidActionException("No timer is running");
  }

  /** The latest point before the current one, EXTRA excluded, that is a rewind point (see rewindPoints). */
  private Point previousSubphaseTarget(Game game) {
    Point current = current(game);
    return rewindPoints(game).stream()
        .filter(p -> p.subphase() != GameSubPhase.EXTRA && p.compareTo(current) <= 0)
        .max(Comparator.naturalOrder())
        .orElseThrow(() -> new InvalidActionException("Nothing to undo"));
  }

  /** The start of the latest phase (night or day) before the current one that is a rewind point (see rewindPoints). */
  private Point previousPhaseTarget(Game game) {
    Point currentPhase = current(game).phaseStart();
    return rewindPoints(game).stream()
        .map(Point::phaseStart)
        .filter(p -> p.compareTo(currentPhase) <= 0)
        .max(Comparator.naturalOrder())
        .orElseThrow(() -> new InvalidActionException("Nothing to undo"));
  }

  /** Deletes what happened from the target on, then puts the game back at the target (reopening it if it ended). */
  private void rewindTo(Game game, Point target) {
    gameActionRepository.deleteFrom(game, target.round(), subphasesFrom(target.subphase()));
    clearDeathsFrom(game, target);
    moveTo(game, target);
  }

  /** Clears the death fields of the seats that died at the target or later. */
  private void clearDeathsFrom(Game game, Point target) {
    for (GamePlayer seat : gamePlayerRepository.findSeats(game)) {
      if (seat.getDeathRound() != null && deathPoint(seat).compareTo(target) >= 0) {
        seat.setDeathRound(null);
        seat.setDeathPhase(null);
        seat.setDeathSubphase(null);
        seat.setDiedAt(null);
      }
    }
  }

  /** Sets round, phase and subphase back to the target; an ended game is reopened and gets its timer again. */
  private static void moveTo(Game game, Point target) {
    game.setRound(target.round());
    game.setSubphase(target.subphase());
    game.setPhase(target.subphase() == GameSubPhase.NIGHT ? GamePhase.NIGHT : GamePhase.DAY);
    game.setEliminatedSeat(null);
    game.setEndedAt(null);
    game.setWinner(null);
    GameTimer.restart(game);
  }

  /** The subphases from the given one to the end of the round, EXTRA included. */
  private static List<GameSubPhase> subphasesFrom(GameSubPhase from) {
    return Arrays.stream(GameSubPhase.values()).filter(s -> s.compareTo(from) >= 0).toList();
  }

  /** Every point of the game where something is recorded: an action, or a death. */
  private List<Point> pointsWithRows(Game game) {
    return Stream.concat(
            gameActionRepository.findLog(game).stream().map(a -> new Point(a.getRound(), a.getSubphase())),
            gamePlayerRepository.findSeats(game).stream()
                .filter(seat -> seat.getDeathRound() != null)
                .map(GameCommandService::deathPoint))
        .distinct()
        .toList();
  }

  /** Where a rewind may land: the points with something recorded, and the start of every earlier phase (a skipped day records nothing). */
  private List<Point> rewindPoints(Game game) {
    return Stream.concat(pointsWithRows(game).stream(), earlierPhaseStarts(game)).distinct().toList();
  }

  /** The night and the vote of each earlier round, and tonight if the day is running. */
  private static Stream<Point> earlierPhaseStarts(Game game) {
    int round = game.getRound();
    Stream<Point> earlierRounds = IntStream.range(1, round)
        .boxed()
        .flatMap(r -> Stream.of(new Point(r, GameSubPhase.NIGHT), new Point(r, GameSubPhase.VOTE)));
    Stream<Point> tonight = game.getPhase() == GamePhase.DAY
        ? Stream.of(new Point(round, GameSubPhase.NIGHT))
        : Stream.empty();
    return Stream.concat(earlierRounds, tonight);
  }

  private static Point deathPoint(GamePlayer seat) {
    return new Point(seat.getDeathRound(), seat.getDeathSubphase());
  }

  private static Point current(Game game) {
    return new Point(game.getRound(), game.getSubphase());
  }

  /**
   * A moment of the game: a round and a subphase. Ordered by round, then by subphase
   * (NIGHT before VOTE, ..., EXTRA last): the night of round N comes before its day.
   */
  private record Point(int round, GameSubPhase subphase) implements Comparable<Point> {

    @Override
    public int compareTo(Point other) {
      int byRound = Integer.compare(round, other.round);
      return byRound != 0 ? byRound : subphase.compareTo(other.subphase);
    }

    /** The first point of the phase this point belongs to: the night, or the vote that opens the day. */
    Point phaseStart() {
      return new Point(round, subphase == GameSubPhase.NIGHT ? GameSubPhase.NIGHT : GameSubPhase.VOTE);
    }
  }
}
