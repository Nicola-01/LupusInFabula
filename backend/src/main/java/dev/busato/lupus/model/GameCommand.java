package dev.busato.lupus.model;

/** A command the master sends outside the play steps: see {@code service/GameCommandService}. */
public enum GameCommand {
  /** Ends the game as a draw. */
  END_GAME,
  /** Goes back to the start of the previous phase (or reopens an ended game). */
  PREVIOUS_PHASE,
  /** Goes back to the previous subphase, or redoes the current one if something happened in it. */
  PREVIOUS_SUBPHASE,
  /** Skips the first day's vote: round 2 starts with the night. */
  SKIP_DAY,
  /** Adds minutes to the running timer, also after it expired. */
  TIMER_EXTEND,
  /** Makes the running timer expire now. */
  TIMER_EXPIRE,
  /** MASTER_FREE only, after the deadline: the step resolves with what the players sent (any seated player may send it). */
  TIMEOUT
}
