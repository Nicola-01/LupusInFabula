package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The seer asks if a player is a wolf. The hamster dies and the seer learns nothing. */
public final class SeerBehavior implements RoleBehavior {

  /** Roles the seer sees as wolves (rules.md 4.9): puppy, giuda and farmer look good. */
  private static final Set<Role> SEEN_AS_WOLF =
      EnumSet.of(Role.WOLF, Role.BERSERKER, Role.DORKY, Role.EXPLORER);

  /** True if the seer and the medium see this role as a wolf. */
  public static boolean seenAsWolf(Role role) {
    return SEEN_AS_WOLF.contains(role);
  }

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() ? Set.of(ActionType.INVESTIGATE) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.aliveOthers(table, me);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    Seat target = table.seat(action.target());
    if (target.role() == Role.HAMSTER) {
      state.kill(target.seat());
    } else {
      state.insight(me.seat(), target.seat(), seenAsWolf(target.role()));
    }
  }
}
