package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionOutcome;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;

/**
 * An action already in the log (D10: the state of the powers is computed from these). target is the chosen seat;
 * landedOn the real one after a swap (null if unchanged); outcome as in ResolvedAction.
 */
public record PastAction(
    int round,
    GamePhase phase,
    GameSubPhase subphase,
    int actor,
    ActionType type,
    Integer target,
    boolean blocked,
    Integer landedOn,
    ActionOutcome outcome) {

  /** An action with no swap and no outcome (every row before the new roles, and most tests). */
  public PastAction(
      int round, GamePhase phase, GameSubPhase subphase, int actor, ActionType type, Integer target, boolean blocked) {
    this(round, phase, subphase, actor, type, target, blocked, null, null);
  }

  /** The seat the action really reached: landedOn if swapped, else the chosen target. */
  public Integer landed() {
    return landedOn != null ? landedOn : target;
  }
}
