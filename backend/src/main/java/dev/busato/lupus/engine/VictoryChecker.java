package dev.busato.lupus.engine;

import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/** Who wins, if anybody, after the night or the day (section 7 and rules 12-16 of rules.md). */
public final class VictoryChecker {

  /** Rule 14, 16: they count for no side. */
  private static final Set<Role> NO_SIDE = EnumSet.of(Role.GIUDA, Role.ILLUSIONIST, Role.DORKY);

  /** Rule 14: the others who can still kill a wolf. */
  private static final Set<Role> WOLF_KILLERS =
      EnumSet.of(Role.SHERIFF, Role.KAMIKAZE, Role.SAM, Role.PLAGUE_SPREADER);

  private VictoryChecker() {}

  /** table must already reflect today's/tonight's deaths. executedToday = the seat burnt at the stake this day, or null. */
  public static Optional<WinFaction> check(Table table, Integer executedToday) {
    // rule 12: the jester wins only if burnt at the stake
    if (executedToday != null && table.seat(executedToday).role() == Role.JESTER) {
      return Optional.of(WinFaction.JESTER);
    }
    // rule 15: no wolves left, the farmers win (the hamster if it is alive, section 7.2)
    if (table.aliveInPack() == 0) {
      boolean hamsterAlive = table.alive().stream().anyMatch(s -> s.role() == Role.HAMSTER);
      return Optional.of(hamsterAlive ? WinFaction.HAMSTER : WinFaction.FARMERS);
    }
    // rule 14: the others, without the roles that count for no side
    long others = table.alive().stream()
        .filter(s -> !table.inPack(s) && !NO_SIDE.contains(s.role()))
        .count();
    long pack = table.aliveInPack();
    if (pack > others) {
      return Optional.of(WinFaction.WOLVES);
    }
    boolean nobodyCanKill = table.alive().stream()
        .noneMatch(s -> !table.inPack(s) && WOLF_KILLERS.contains(s.role()));
    if (pack == others && nobodyCanKill) {
      return Optional.of(WinFaction.WOLVES);
    }
    return Optional.empty();
  }
}
