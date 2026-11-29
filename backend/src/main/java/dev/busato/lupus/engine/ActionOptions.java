package dev.busato.lupus.engine;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** What can be sent in a subphase, for the master's screen. Uses the same rules as the resolvers. */
public final class ActionOptions {

  private ActionOptions() {}

  /** What can be sent in this subphase. eliminated: the voted seat (EXTRA only, else null); candidates: of the current ballot (else empty). */
  public static List<ActionOption> of(Table table, GameSubPhase subphase, Integer eliminated, List<Integer> candidates) {
    List<ActionOption> options = new ArrayList<>();
    switch (subphase) {
      case NIGHT -> night(table, options);
      case VOTE, BALLOT_1, BALLOT_2 -> votingStep(table, subphase, candidates, options);
      case EXTRA -> afterStake(table, eliminated, options);
    }
    return options;
  }

  /** The vote of a voting step (a ballot with one candidate left needs none), then the plague. */
  private static void votingStep(Table table, GameSubPhase subphase, List<Integer> candidates, List<ActionOption> options) {
    List<Integer> targets = DayResolver.targets(table, subphase, candidates);
    // a ballot with one candidate left needs no vote
    if (subphase == GameSubPhase.VOTE || targets.size() > 1) {
      List<Integer> voters = DayResolver.voters(table, subphase, candidates);
      options.add(new ActionOption(ActionType.VOTE, voters, targets, true));
    }
    plague(table, null, options);
  }

  /** After the stake: the plague (the eliminated cannot be hit) and, if he is Sam, his revenge on another alive seat. */
  private static void afterStake(Table table, Integer eliminated, List<ActionOption> options) {
    plague(table, eliminated, options);
    if (table.seat(eliminated).role() == Role.SAM) {
      List<Integer> others = table.alive().stream()
          .map(Seat::seat)
          .filter(s -> !Objects.equals(s, eliminated))
          .toList();
      options.add(new ActionOption(ActionType.REVENGE, List.of(eliminated), others, false));
    }
  }

  /**
   * The pack's attacks, then the single action of every other alive seat. The pack sends one attack:
   * a MAUL (required only if no EXPLORE or RAGE is offered), an EXPLORE, or two RAGE (optional).
   */
  private static void night(Table table, List<ActionOption> options) {
    packAttacks(table, options);
    for (Seat seat : table.alive()) {
      if (table.inPack(seat)) continue;
      roleActions(table, seat, options);
    }
  }

  /** The pack's options: one MAUL option (required only if no other attack is offered), then one per EXPLORE and RAGE. */
  private static void packAttacks(Table table, List<ActionOption> options) {
    List<Seat> maulers = seatsWith(table, ActionType.MAUL);
    List<Seat> explorers = seatsWith(table, ActionType.EXPLORE);
    List<Seat> berserkers = seatsWith(table, ActionType.RAGE);
    boolean alternatives = !explorers.isEmpty() || !berserkers.isEmpty();
    if (!maulers.isEmpty()) {
      List<Integer> actors = maulers.stream().map(Seat::seat).toList();
      options.add(new ActionOption(ActionType.MAUL, actors, targetsOf(table, maulers.get(0), ActionType.MAUL), !alternatives));
    }
    for (Seat seat : explorers) {
      options.add(new ActionOption(ActionType.EXPLORE, List.of(seat.seat()), targetsOf(table, seat, ActionType.EXPLORE), false));
    }
    for (Seat seat : berserkers) {
      options.add(new ActionOption(ActionType.RAGE, List.of(seat.seat()), targetsOf(table, seat, ActionType.RAGE), false));
    }
  }

  /** The night actions of one seat, sorted by name; an action that cannot be passed is required. */
  private static void roleActions(Table table, Seat seat, List<ActionOption> options) {
    RoleBehavior behavior = Roles.of(seat.role());
    List<ActionType> types = behavior.nightActions(table, seat).stream()
        .sorted(Comparator.comparing(ActionType::name))
        .toList();
    for (ActionType type : types) {
      options.add(new ActionOption(type, List.of(seat.seat()), targetsOf(table, seat, type), !behavior.mayPass(type)));
    }
  }

  /** Alive seats that may send this night action now. */
  private static List<Seat> seatsWith(Table table, ActionType type) {
    return table.alive().stream()
        .filter(s -> Roles.of(s.role()).nightActions(table, s).contains(type))
        .toList();
  }

  /** The plague: the spreader (alive or dead) hits one of today's anointed, except the excluded seat. */
  private static void plague(Table table, Integer excluded, List<ActionOption> options) {
    List<Integer> anointed = DayResolver.anointedToday(table).stream()
        .filter(s -> !Objects.equals(s, excluded))
        .toList();
    List<Integer> spreaders = table.seats().stream()
        .filter(s -> s.role() == Role.PLAGUE_SPREADER)
        .map(Seat::seat)
        .toList();
    if (!anointed.isEmpty() && !spreaders.isEmpty()) {
      options.add(new ActionOption(ActionType.PLAGUE, spreaders, anointed, false));
    }
  }

  /** The seats the rules allow as target of this action: the same list the resolver validates against. */
  private static List<Integer> targetsOf(Table table, Seat actor, ActionType type) {
    return Roles.of(actor.role()).targets(table, actor, type);
  }
}
