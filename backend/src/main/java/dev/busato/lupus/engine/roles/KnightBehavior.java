package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.PastAction;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Role;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** The knight protects a player from the pack. Protecting the hamster kills it. */
public final class KnightBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.PROTECT) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    Integer last = lastNightProtection(table, me);
    return RoleChecks.aliveOthers(table, me).stream().filter(s -> !Objects.equals(s, last)).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    Seat target = table.seat(action.target());
    state.protect(target.seat());
    if (target.role() == Role.HAMSTER) {
      state.kill(target.seat());
    }
  }

  /** Target of the knight's PROTECT last night, blocked or not (rule 39); null if none. */
  static Integer lastNightProtection(Table table, Seat me) {
    for (PastAction past : table.history()) {
      if (past.round() == table.round() - 1
          && past.actor() == me.seat()
          && past.type() == ActionType.PROTECT) {
        return past.target();
      }
    }
    return null;
  }
}
