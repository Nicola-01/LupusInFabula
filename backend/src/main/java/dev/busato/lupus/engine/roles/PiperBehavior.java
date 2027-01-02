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
 * The piper: charms one living player a night, two from 8 players (fewer if fewer are left to charm). He wins when he lives
 * and every other living player is charmed. Nobody left to charm: no action.
 */
public final class PiperBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() && !targets(table, me, ActionType.CHARM).isEmpty() ? Set.of(ActionType.CHARM) : Set.of();
  }

  @Override
  public int count(Table table, Seat me, ActionType type) {
    int perNight = table.seats().size() >= 8 ? 2 : 1;
    return Math.min(perNight, targets(table, me, type).size());
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    Set<Integer> charmed = table.charmed();
    return RoleChecks.aliveOthers(table, me).stream().filter(s -> !charmed.contains(s)).toList();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // the charm has no effect of its own: the marks come from the history (Table.charmed)
  }
}
