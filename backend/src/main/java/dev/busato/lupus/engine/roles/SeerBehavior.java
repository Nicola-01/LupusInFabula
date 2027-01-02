package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.NightState;
import dev.busato.lupus.engine.RoleBehavior;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.util.List;
import java.util.Set;

/**
 * The seer asks if a player is a wolf. Probing the hamster kills it; the seer still gets the answer
 * (not a wolf).
 */
public final class SeerBehavior implements RoleBehavior {

  /**
   * True if the seer and the medium see this seat as a wolf (rules.md 4.9, 12). Giuda and the farmers
   * look good. The puppy is a wolf only while he may attack; the dorky only in the pack, unless the
   * DORKY_SEEN_AS_WOLF setting is on.
   */
  public static boolean seenAsWolf(Table table, Seat target) {
    return switch (target.role()) {
      case WOLF, WOLF_BOMBER, BERSERKER, EXPLORER -> true;
      case PUPPY -> table.puppyMayAttack();
      case DORKY -> table.inPack(target) || table.settings().contains(GameSetting.DORKY_SEEN_AS_WOLF);
      default -> false;
    };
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
    if (target.role() == Role.HAMSTER) state.kill(target.seat());
    // the forger's disguise turns the answer over: the seer reads the landed seat
    boolean wolf = seenAsWolf(table, target) != state.isDisguised(target.seat());
    state.insight(me.seat(), target.seat(), wolf);
  }
}
