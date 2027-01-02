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

/**
 * The wolf: a core pack member, sends the pack's MAUL (the resolver checks that the pack sends one
 * attack). The target rule of the pack is here, shared by every role that attacks with the pack.
 */
public final class PackBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() && table.inPack(me) ? Set.of(ActionType.MAUL) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return packTargets(table);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    state.maul(table, action.target(), me.role() == Role.WOLF_BOMBER);
  }

  /** What the pack may attack: alive seats outside the pack (the puppy is always in it). */
  public static List<Integer> packTargets(Table table) {
    return table.alive().stream()
        .filter(s -> !table.inPack(s))
        .map(Seat::seat)
        .toList();
  }
}
