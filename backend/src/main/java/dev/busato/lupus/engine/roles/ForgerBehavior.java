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

/** The forger: disguises a living player (himself too) for the night: a seer asking about him gets the opposite answer. */
public final class ForgerBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.DISGUISE) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    Integer last = RoleChecks.lastNightTarget(table, me, type);
    return RoleChecks.alive(table).stream().filter(s -> !Objects.equals(s, last)).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    state.disguise(action.target());
  }
}
