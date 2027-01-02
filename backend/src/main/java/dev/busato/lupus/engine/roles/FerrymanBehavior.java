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
 * The ferryman: chooses two different living seats (himself too), and they swap: whoever aims at one lands on the other.
 * The swap itself is read by NightResolver; this behaviour only sends it.
 */
public final class FerrymanBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.SWAP) : Set.of();
  }

  @Override
  public int count(Table table, Seat me, ActionType type) {
    return 2;
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.alive(table);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // the swap has no effect of its own: NightResolver moves the targets before the actions are applied
  }
}
