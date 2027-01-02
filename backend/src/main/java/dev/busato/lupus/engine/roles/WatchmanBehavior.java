package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import java.util.List;
import java.util.Set;

/** The watchman: watches a living player. Who went there comes from the visits of the night (Visits.visitorsOf), not from here. */
public final class WatchmanBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.WATCH) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.aliveOthers(table, me);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // the watch has no effect: the visits of the night are the answer (Visits.visitorsOf)
  }
}
