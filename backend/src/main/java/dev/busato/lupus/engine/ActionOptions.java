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
      case VOTE, BALLOT_1, BALLOT_2 -> {
        List<Integer> targets = DayResolver.targets(table, subphase, candidates);
        // a ballot with one candidate left needs no vote
        if (subphase == GameSubPhase.VOTE || targets.size() > 1) {
          List<Integer> voters = DayResolver.voters(table, subphase, candidates);
          options.add(new ActionOption(ActionType.VOTE, voters, targets, true));
        }
        plague(table, null, options);
      }
      case EXTRA -> {
        plague(table, eliminated, options);
        if (table.seat(eliminated).role() == Role.SAM) {
          List<Integer> others = table.alive().stream()
              .map(Seat::seat)
              .filter(s -> !Objects.equals(s, eliminated))
              .toList();
          options.add(new ActionOption(ActionType.REVENGE, List.of(eliminated), others, false));
        }
      }
    }
    return options;
  }

  /** One MAUL for the whole pack, then the single action of every other alive seat. */
  private static void night(Table table, List<ActionOption> options) {
    List<Integer> pack = table.alive().stream().filter(s -> isPack(table, s)).map(Seat::seat).toList();
    if (!pack.isEmpty()) {
      Seat first = table.seat(pack.get(0));
      options.add(new ActionOption(ActionType.MAUL, pack, targetsOf(table, first, ActionType.MAUL), true));
    }
    for (Seat seat : table.alive()) {
      if (isPack(table, seat)) continue;
      RoleBehavior behavior = Roles.of(seat.role());
      List<ActionType> types = behavior.nightActions(table, seat).stream()
          .sorted(Comparator.comparing(ActionType::name))
          .toList();
      for (ActionType type : types) {
        options.add(new ActionOption(type, List.of(seat.seat()), targetsOf(table, seat, type), !behavior.mayPass(type)));
      }
    }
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

  /** The pack rule of NightResolver: a seat that can maul is a pack member. */
  private static boolean isPack(Table table, Seat seat) {
    return Roles.of(seat.role()).nightActions(table, seat).contains(ActionType.MAUL);
  }
}
