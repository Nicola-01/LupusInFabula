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
 * The explorer: a core pack member. Sends the pack's MAUL, or once per game an EXPLORE, which kills
 * through the knight's protection (rules.md 12, 2 and 21 for the immunities). The illusionist's block stops the
 * MAUL but not the EXPLORE (rules.md 12, regola 27).
 */
public final class ExplorerBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    if (!me.alive()) return Set.of();
    return RoleChecks.used(table, ActionType.EXPLORE) ? Set.of(ActionType.MAUL) : Set.of(ActionType.MAUL, ActionType.EXPLORE);
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return PackBehavior.packTargets(table);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    if (action.type() == ActionType.EXPLORE) {
      state.strike(table, action.target());
    } else {
      state.maul(table, action.target());
    }
  }
}
