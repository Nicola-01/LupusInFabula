package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionOutcome;

/**
 * An action of the night, with its outcome. blocked = the actor was blocked and the effect did not happen.
 * action keeps the CHOSEN target; landedOn is the real target after a ferryman's swap (null if unchanged).
 * outcome is null when nothing special happened (see ActionOutcome).
 */
public record ResolvedAction(Action action, boolean blocked, Integer landedOn, ActionOutcome outcome) {

  /** An action with no swap and no outcome. */
  public ResolvedAction(Action action, boolean blocked) {
    this(action, blocked, null, null);
  }

  /** The seat the action really reached: landedOn if swapped, else the chosen target (null = no target). */
  public Integer landed() {
    return landedOn != null ? landedOn : action.target();
  }
}
