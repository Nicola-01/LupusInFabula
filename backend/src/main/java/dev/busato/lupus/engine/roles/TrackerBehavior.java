package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import java.util.List;
import java.util.Set;

/** The tracker: tracks a living player. Where he went comes from the visits of the night (Visits.housesOf), not from here. */
public final class TrackerBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.TRACK) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.aliveOthers(table, me);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // the track has no effect: the visits of the night are the answer (Visits.housesOf)
  }
}
