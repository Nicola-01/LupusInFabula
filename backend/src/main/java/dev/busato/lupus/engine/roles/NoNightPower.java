package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import java.util.List;
import java.util.Set;

/** Roles without a night power (farmer, mason, hobbit, hamster, ...): they send nothing. */
public final class NoNightPower implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return List.of();
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {}
}
