package dev.busato.lupus.service;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSubPhase;
import java.time.Duration;
import java.time.Instant;

/**
 * The deadline of the running subphase. The backend never expires anything by itself: it only keeps the
 * deadline, the frontend counts down and the master sends the command when time is up. In MASTER_FREE
 * the backend checks the deadline when a player sends TIMEOUT.
 */
final class GameTimer {

  private GameTimer() {}

  /** Starts the timer of a new subphase; none if the game has no timer, has ended, or is in EXTRA. */
  static void restart(Game game) {
    if (game.getTimerMinutes() == null || game.getEndedAt() != null || game.getSubphase() == GameSubPhase.EXTRA) {
      game.setDeadline(null);
    } else {
      game.setDeadline(Instant.now().plus(Duration.ofMinutes(game.getTimerMinutes())));
    }
  }

  /** True if the game moved on since the start of a step: another round or subphase, or it ended. */
  static boolean moved(Game game, int round, GameSubPhase before) {
    return game.getRound() != round || game.getSubphase() != before || game.getEndedAt() != null;
  }

  /** Restarts the timer if the game moved on; a plague in the same subphase does not. */
  static void restartIfMoved(Game game, int round, GameSubPhase before) {
    if (moved(game, round, before)) restart(game);
  }

  /** Adds minutes to the deadline, from the deadline or from now if it already passed. Caller checks it is running. */
  static void extend(Game game, int minutes) {
    Instant now = Instant.now();
    Instant from = game.getDeadline().isAfter(now) ? game.getDeadline() : now;
    game.setDeadline(from.plus(Duration.ofMinutes(minutes)));
  }

  /** Makes the running timer expire now. Caller checks it is running. */
  static void expire(Game game) {
    game.setDeadline(Instant.now());
  }
}
