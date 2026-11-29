package dev.busato.lupus.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSubPhase;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class GameTimerTest {

  private static Game game(Integer timerMinutes, GameSubPhase subphase) {
    return Game.builder().timerMinutes(timerMinutes).subphase(subphase).build();
  }

  /** True if the deadline is within a second of the expected instant. */
  private static boolean about(Instant deadline, Instant expected) {
    return Duration.between(expected, deadline).abs().toMillis() < 1000;
  }

  @Test
  void restart_withoutTimerOrInExtra_hasNoDeadline() {
    Game noTimer = game(null, GameSubPhase.VOTE);
    noTimer.setDeadline(Instant.now());
    GameTimer.restart(noTimer);
    assertNull(noTimer.getDeadline());

    Game extra = game(5, GameSubPhase.EXTRA);
    GameTimer.restart(extra);
    assertNull(extra.getDeadline());
  }

  @Test
  void restart_endedGame_hasNoDeadline() {
    Game ended = game(5, GameSubPhase.NIGHT);
    ended.setEndedAt(Instant.now());
    GameTimer.restart(ended);
    assertNull(ended.getDeadline());
  }

  @Test
  void restart_setsNowPlusTimer() {
    Game g = game(5, GameSubPhase.NIGHT);
    GameTimer.restart(g);
    assertTrue(about(g.getDeadline(), Instant.now().plus(Duration.ofMinutes(5))));
  }

  @Test
  void extend_afterExpiry_countsFromNow() {
    Game g = game(5, GameSubPhase.VOTE);
    g.setDeadline(Instant.now().minus(Duration.ofMinutes(10)));
    GameTimer.extend(g, 3);
    assertTrue(about(g.getDeadline(), Instant.now().plus(Duration.ofMinutes(3))));
  }

  @Test
  void extend_beforeExpiry_countsFromDeadline() {
    Game g = game(5, GameSubPhase.VOTE);
    Instant deadline = Instant.now().plus(Duration.ofMinutes(2));
    g.setDeadline(deadline);
    GameTimer.extend(g, 3);
    assertTrue(about(g.getDeadline(), deadline.plus(Duration.ofMinutes(3))));
  }

  @Test
  void expire_setsDeadlineToNow() {
    Game g = game(5, GameSubPhase.VOTE);
    g.setDeadline(Instant.now().plus(Duration.ofMinutes(4)));
    GameTimer.expire(g);
    assertFalse(g.getDeadline().isAfter(Instant.now()));
  }
}
