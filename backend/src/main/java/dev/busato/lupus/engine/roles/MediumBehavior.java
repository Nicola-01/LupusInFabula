package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Role;
import java.util.List;
import java.util.Set;

/** The medium asks if a dead player was a wolf. Not on the first night, and only if someone is dead. */
public final class MediumBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    boolean someoneDead = table.seats().stream().anyMatch(s -> !s.alive());
    if (!me.alive() || table.isFirstNight() || !someoneDead) return Set.of();
    return Set.of(ActionType.LOOK);
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return table.seats().stream().filter(s -> !s.alive()).map(Seat::seat).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    Seat target = table.seat(action.target());
    // rule 44: a dead puppy or dorky is always a wolf for the medium, whatever the pack is now
    boolean wolf = target.role() == Role.PUPPY || target.role() == Role.DORKY || SeerBehavior.seenAsWolf(table, target);
    state.insight(me.seat(), target.seat(), wolf);
  }
}
