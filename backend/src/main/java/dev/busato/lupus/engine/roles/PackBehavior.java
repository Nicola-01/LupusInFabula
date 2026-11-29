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
 * The wolf pack: any alive pack member may be the attacker of the one MAUL of the night (the
 * resolver checks that the pack sends exactly one). Wolves, puppy, berserker and explorer use this.
 */
public final class PackBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.MAUL) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.alive(table).stream().filter(s -> !table.inPack(table.seat(s))).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    state.maul(table, action.target());
  }
}
