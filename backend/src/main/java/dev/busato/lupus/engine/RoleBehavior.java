package dev.busato.lupus.engine;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import java.util.List;
import java.util.Set;

/** Validation and effect of one role's night power. One implementation per role, in engine/roles. */
public interface RoleBehavior {

  /** Night action types this seat may send tonight; empty = it sends nothing. */
  Set<ActionType> nightActions(Table table, Seat me);

  /** True if this action may have no target (null), e.g. the sheriff doesn't shoot. */
  default boolean mayPass(ActionType type) {
    return false;
  }

  /** Seats this seat may choose for this action tonight, ascending. The only place where the target rules of a role live. */
  List<Integer> targets(Table table, Seat me, ActionType type);

  /** How many distinct targets this action takes, one Action each: 2 for the berserker's rage and the ferryman's swap. */
  default int count(Table table, Seat me, ActionType type) {
    return 1;
  }

  /** Throws if the action's target is not one of targets(). The resolver has already checked the seat exists. */
  default void validate(Table table, Seat me, Action action) {
    if (!targets(table, me, action.type()).contains(action.target())) {
      throw new InvalidActionException(
          "Seat " + me.seat() + " cannot choose seat " + action.target() + " for " + action.type());
    }
  }

  /** The effect, called by NightResolver in its fixed order, only if the action is not blocked. */
  void apply(Table table, Seat me, Action action, NightState state);
}
