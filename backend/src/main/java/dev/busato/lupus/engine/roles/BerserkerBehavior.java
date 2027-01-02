package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import java.util.List;
import java.util.Set;

/**
 * The berserker: a core pack member. Sends the pack's MAUL, or once per game two RAGE instead of it
 * (rules.md 12, 8). A rage kills the target through the knight; the berserker dies after the night.
 */
public final class BerserkerBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    if (!me.alive()) return Set.of();
    return RoleChecks.used(table, ActionType.RAGE) ? Set.of(ActionType.MAUL) : Set.of(ActionType.MAUL, ActionType.RAGE);
  }

  @Override
  public int count(Table table, Seat me, ActionType type) {
    return type == ActionType.RAGE ? 2 : 1;
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return PackBehavior.packTargets(table);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    if (action.type() == ActionType.RAGE) {
      // the berserker's own death is decided by NightResolver.berserkerDeath (blocked rages do not kill him)
      state.strike(table, action.target());
    } else {
      state.maul(table, action.target());
    }
  }
}
