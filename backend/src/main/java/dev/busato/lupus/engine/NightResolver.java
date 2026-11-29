package dev.busato.lupus.engine;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Resolves one night: validates all the actions, then applies them in a fixed order (rules.md section 5). */
public final class NightResolver {

  /** BLOCK first (it decides who is blocked), then the effects in the order of the old code. */
  private static final List<ActionType> ORDER =
      List.of(
          ActionType.BLOCK,
          ActionType.PROTECT,
          ActionType.MAUL,
          ActionType.INVESTIGATE,
          ActionType.SHOT,
          ActionType.PLAGUE,
          ActionType.LOOK);

  private NightResolver() {}

  /** Validates the whole night (master mode: all actions in one request), then applies it. */
  public static NightResult resolve(Table table, List<Action> actions) {
    validate(table, actions);

    NightState state = new NightState();
    List<Action> ordered =
        actions.stream().sorted(Comparator.comparingInt(a -> ORDER.indexOf(a.type()))).toList();
    List<ResolvedAction> resolved = new ArrayList<>();
    for (Action action : ordered) {
      // a blocked action is kept in the result but not applied; the visit still counts
      boolean blocked = state.isBlocked(action.actor());
      if (!blocked) {
        Seat actor = findSeat(table, action.actor());
        Roles.of(actor.role()).apply(table, actor, action, state);
      }
      if (action.target() != null) {
        state.visit(action.actor(), action.target());
      }
      resolved.add(new ResolvedAction(action, blocked));
    }

    // rules.md 12, regola 23: with ILLUSIONIST_BLOCK the blocked seats are not told
    Set<Integer> toldBlocked =
        table.settings().contains(GameSetting.ILLUSIONIST_BLOCK) ? Set.of() : state.blocked();
    return new NightResult(
        List.copyOf(resolved),
        state.deaths(),
        state.insights(),
        state.anointed(),
        toldBlocked);
  }

  private static void validate(Table table, List<Action> actions) {
    Set<Integer> actors = new HashSet<>();
    int mauls = 0;
    for (Action action : actions) {
      Seat actor = findSeat(table, action.actor());
      if (actor == null) {
        throw new InvalidActionException("No seat " + action.actor());
      }
      if (!actor.alive()) {
        throw new InvalidActionException("Seat " + actor.seat() + " is dead and cannot act");
      }
      if (!actors.add(actor.seat())) {
        throw new InvalidActionException("Seat " + actor.seat() + " sent more than one action");
      }

      RoleBehavior behavior = Roles.of(actor.role());
      if (!behavior.nightActions(table, actor).contains(action.type())) {
        throw new InvalidActionException(
            "Role " + actor.role() + " cannot send " + action.type() + " tonight");
      }
      if (action.target() == null) {
        if (!behavior.mayPass(action.type())) {
          throw new InvalidActionException("Seat " + actor.seat() + " must choose a target");
        }
      } else {
        if (findSeat(table, action.target()) == null) {
          throw new InvalidActionException("No seat " + action.target());
        }
        behavior.validate(table, actor, action);
      }
      if (action.type() == ActionType.MAUL) {
        mauls++;
      }
    }

    // the pack counts as one: exactly one maul, and the other pack members send nothing
    boolean packAlive = table.alive().stream().anyMatch(s -> isPack(table, s));
    if (packAlive && mauls != 1) {
      throw new InvalidActionException("The pack must send exactly one maul");
    }
    for (Seat seat : table.alive()) {
      if (isPack(table, seat)) continue;
      // a seat is required only if one of its actions cannot be passed (the sheriff may send nothing)
      RoleBehavior behavior = Roles.of(seat.role());
      boolean required = behavior.nightActions(table, seat).stream().anyMatch(type -> !behavior.mayPass(type));
      if (required && !actors.contains(seat.seat())) {
        throw new InvalidActionException("Seat " + seat.seat() + " must send its night action");
      }
    }
  }

  /** A seat of the pack: alive and allowed to maul. */
  private static boolean isPack(Table table, Seat seat) {
    return Roles.of(seat.role()).nightActions(table, seat).contains(ActionType.MAUL);
  }

  /** Null if there is no such seat. */
  private static Seat findSeat(Table table, int number) {
    return table.seats().stream().filter(s -> s.seat() == number).findFirst().orElse(null);
  }
}
