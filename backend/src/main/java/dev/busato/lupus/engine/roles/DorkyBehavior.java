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
 * The dorky: outside the pack he points at a living player every night, with no effect (required).
 * Once in the pack he mauls like a wolf (rules.md 12, 19).
 */
public final class DorkyBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    if (!me.alive()) return Set.of();
    return table.inPack(me) ? Set.of(ActionType.MAUL) : Set.of(ActionType.POINT);
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return type == ActionType.MAUL ? PackBehavior.packTargets(table) : RoleChecks.aliveOthers(table, me);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // the pointing has no effect tonight: the pack reads it from the history (Table.inPack)
    if (action.type() == ActionType.MAUL) {
      state.maul(table, action.target());
    }
  }
}
