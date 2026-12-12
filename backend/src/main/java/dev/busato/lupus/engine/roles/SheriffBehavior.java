package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.RoleType;
import java.util.List;
import java.util.Set;

/** The sheriff shoots a player: an evil or victory-stealing target dies, any other target kills the sheriff. */
public final class SheriffBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.SHOT) : Set.of();
  }

  @Override
  public boolean mayPass(ActionType type) {
    return type == ActionType.SHOT;
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.aliveOthers(table, me);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    if (action.target() == null) return;
    Seat target = table.seat(action.target());
    RoleType type = target.role().getType();
    if (type == RoleType.EVIL || type == RoleType.VICTORY_STEALER) {
      state.kill(target.seat());
    } else {
      state.kill(me.seat());
    }
  }
}
