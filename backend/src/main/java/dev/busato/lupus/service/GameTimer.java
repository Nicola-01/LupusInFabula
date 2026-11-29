package dev.busato.lupus.service;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSubPhase;
import java.time.Duration;
import java.time.Instant;

/**
 * The deadline of the running subphase. The backend never expires anything by itself: it only keeps the
 * deadline, the frontend counts down and the master sends the command when time is up.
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
