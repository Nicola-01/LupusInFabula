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
 * The puppy: always in the pack, but he attacks only when no other pack member is alive, and not on
 * the first night alone (rules.md 12, 18, 31).
 */
public final class PuppyBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() && table.puppyMayAttack() ? Set.of(ActionType.MAUL) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return PackBehavior.packTargets(table);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    state.maul(table, action.target());
  }
}
