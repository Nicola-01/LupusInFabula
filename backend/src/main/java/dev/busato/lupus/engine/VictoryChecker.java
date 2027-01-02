package dev.busato.lupus.engine;

import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/** Who wins, if anybody, after the night or the day (section 7 and rules 12-16 of rules.md). */
public final class VictoryChecker {

  /** Rule 14: the others who can still kill a wolf. */
  private static final Set<Role> WOLF_KILLERS =
      EnumSet.of(Role.SHERIFF, Role.KAMIKAZE, Role.SAM, Role.PLAGUE_SPREADER);

  private VictoryChecker() {}

  /**
   * table must already reflect today's/tonight's deaths. executedToday = the seat burnt at the stake this day, or null.
   * Order: jester, hangman, vulture, piper (they beat everybody), then wolves or farmers, which the gambler may turn into his win.
   */
  public static Optional<WinFaction> check(Table table, Integer executedToday) {
    Optional<WinFaction> special = specialWin(table, executedToday);
    if (special.isPresent()) return special;
    return sidesWin(table).map(winner -> withGambler(table, winner));
  }

  /** The gambler's rule: when wolves or farmers would win and his bet is alive, he wins instead (even if he is dead). */
  public static WinFaction withGambler(Table table, WinFaction winner) {
    boolean sideWins = winner == WinFaction.FARMERS || winner == WinFaction.WOLVES;
    Integer bet = table.bet();
    boolean betAlive = bet != null && table.seat(bet).alive();
    return sideWins && betAlive ? WinFaction.GAMBLER : winner;
  }

  /** The victory stealers and the jester: they win before the sides. */
  private static Optional<WinFaction> specialWin(Table table, Integer executedToday) {
    // rule 12: the jester wins only if burnt at the stake
    if (executedToday != null && table.seat(executedToday).role() == Role.JESTER) {
      return Optional.of(WinFaction.JESTER);
    }
    if (executedToday != null && hangmanWins(table, executedToday)) {
      return Optional.of(WinFaction.HANGMAN);
    }
    if (vultureWins(table)) {
      return Optional.of(WinFaction.VULTURE);
    }
    if (piperWins(table)) {
      return Optional.of(WinFaction.PIPER);
    }
    return Optional.empty();
  }

  /** The hangman wins if his target is burnt while he lives, or if he is burnt and his target is dead. */
  private static boolean hangmanWins(Table table, int executed) {
    Integer target = table.hangmanTarget();
    Optional<Seat> hangman = table.seats().stream().filter(s -> s.role() == Role.HANGMAN).findFirst();
    if (target == null || hangman.isEmpty()) return false;
    if (executed == target) return hangman.get().alive();
    return executed == hangman.get().seat() && !table.seat(target).alive();
  }

  /** The vulture, alive, has reached the points it needs. */
  private static boolean vultureWins(Table table) {
    boolean alive = table.alive().stream().anyMatch(s -> s.role() == Role.VULTURE);
    return alive && table.vulturePoints() >= table.vulturePointsNeeded();
  }

  /** The piper, alive, and every other living seat is charmed. */
  private static boolean piperWins(Table table) {
    boolean alive = table.alive().stream().anyMatch(s -> s.role() == Role.PIPER);
    Set<Integer> charmed = table.charmed();
    return alive && table.alive().stream().filter(s -> s.role() != Role.PIPER).allMatch(s -> charmed.contains(s.seat()));
  }

  /** Wolves, or farmers (the hamster if alive), when the pack is gone or outnumbers the others. */
  private static Optional<WinFaction> sidesWin(Table table) {
    long pack = packSize(table);
    // rule 15: no wolves left, the farmers win (the hamster if it is alive, section 7.2)
    if (pack == 0) {
      return Optional.of(farmersSide(table));
    }
    long others = othersCount(table);
    if (pack > others) {
      return Optional.of(WinFaction.WOLVES);
    }
    if (pack == others && nobodyCanKill(table)) {
      return Optional.of(WinFaction.WOLVES);
    }
    return Optional.empty();
  }

  /** The pack side: its alive members (the puppy is always one of them). */
  private static long packSize(Table table) {
    return table.aliveInPack();
  }

  /** The farmers' winner: the hamster if it is alive (section 7.2), else the farmers. */
  private static WinFaction farmersSide(Table table) {
    boolean hamsterAlive = table.alive().stream().anyMatch(s -> s.role() == Role.HAMSTER);
    return hamsterAlive ? WinFaction.HAMSTER : WinFaction.FARMERS;
  }

  /** Rule 14: every alive seat outside the pack, whatever its faction. */
  private static long othersCount(Table table) {
    return table.alive().stream().filter(s -> !table.inPack(s)).count();
  }

  /** Rule 14: no alive seat outside the pack can still kill a wolf. */
  private static boolean nobodyCanKill(Table table) {
    return table.alive().stream()
        .noneMatch(s -> !table.inPack(s) && WOLF_KILLERS.contains(s.role()));
  }
}
