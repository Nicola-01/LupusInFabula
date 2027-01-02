package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The harlot: visits a living player, or stays home (no target). Out visiting, she is away; she dies if the house she
 * reaches belongs to the pack. Not the same player two nights running.
 */
public final class HarlotBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.VISIT) : Set.of();
  }

  @Override
  public boolean mayPass(ActionType type) {
    return true;
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    Integer last = RoleChecks.lastNightTarget(table, me, type);
    return RoleChecks.aliveOthers(table, me).stream().filter(s -> !Objects.equals(s, last)).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // a visit to herself is staying home: no effect
    if (action.target() == null || action.target() == me.seat()) return;
    state.leave(me.seat());
    if (table.inPack(table.seat(action.target()))) {
      state.kill(me.seat());
    }
  }
}
