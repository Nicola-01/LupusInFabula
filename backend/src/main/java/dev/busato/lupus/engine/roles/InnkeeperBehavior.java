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
 * The innkeeper: invites a living player to his house for the night. The invitee's action has no effect and he is away;
 * he visits the innkeeper's house (Visits). Not the same player two nights running.
 */
public final class InnkeeperBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() && !targets(table, me, ActionType.INVITE).isEmpty() ? Set.of(ActionType.INVITE) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    Integer last = RoleChecks.lastNightTarget(table, me, type);
    return RoleChecks.aliveOthers(table, me).stream().filter(s -> !Objects.equals(s, last)).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // inviting himself has no effect
    if (action.target() != me.seat()) state.invite(action.target());
  }
}
