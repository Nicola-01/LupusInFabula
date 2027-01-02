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
 * The gambler: bets on a living player until he has a valid bet (not blocked, not sent away). If the bet dies he has lost;
 * if wolves or farmers would win while the bet lives, he wins (VictoryChecker.withGambler).
 */
public final class GamblerBehavior implements RoleBehavior {

  @Override
  public Set<ActionType> nightActions(Table table, Seat me) {
    return me.alive() && table.bet() == null ? Set.of(ActionType.BET) : Set.of();
  }

  @Override
  public List<Integer> targets(Table table, Seat me, ActionType type) {
    return RoleChecks.aliveOthers(table, me);
  }

  @Override
  public void apply(Table table, Seat me, Action action, NightState state) {
    // the bet has no effect of its own: the bet is read from the history (Table.bet)
  }
}
