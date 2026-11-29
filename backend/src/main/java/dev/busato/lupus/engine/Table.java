package dev.busato.lupus.engine;

import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The game in memory: what the resolvers need, built by the service from the database. Immutable. */
public final class Table {

  /** The wolf pack: they see each other and maul together. Dorky and puppy join under conditions (later). */
  public static final Set<Role> PACK = EnumSet.of(Role.WOLF, Role.PUPPY, Role.BERSERKER, Role.EXPLORER);

  private final int round;
  private final List<Seat> seats;
  private final List<PastAction> history;
  private final Set<GameSetting> settings;

  public Table(int round, List<Seat> seats, List<PastAction> history, Set<GameSetting> settings) {
    this.round = round;
    this.seats = seats.stream().sorted(Comparator.comparingInt(Seat::seat)).toList();
    this.history = List.copyOf(history);
    EnumSet<GameSetting> copy = EnumSet.noneOf(GameSetting.class);
    copy.addAll(settings);
    this.settings = Collections.unmodifiableSet(copy);
  }

  public int round() {
    return round;
  }

  /** Ordered by seat. */
  public List<Seat> seats() {
    return seats;
  }

  public List<PastAction> history() {
    return history;
  }

  public Set<GameSetting> settings() {
    return settings;
  }

  /** Throws IllegalArgumentException if there is no such seat. */
  public Seat seat(int seat) {
    return seats.stream()
        .filter(s -> s.seat() == seat)
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("No seat " + seat));
  }

  /** A copy with one seat dead and one more history entry. Used to chain the plague. */
  public Table with(int deadSeat, PastAction extra) {
    List<Seat> changed = seats.stream()
        .map(s -> s.seat() == deadSeat ? new Seat(s.seat(), s.playerId(), s.role(), false) : s)
        .toList();
    List<PastAction> newHistory = new ArrayList<>(history);
    newHistory.add(extra);
    return new Table(round, changed, newHistory, settings);
  }

  /** Alive seats, by seat. */
  public List<Seat> alive() {
    return seats.stream().filter(Seat::alive).toList();
  }

  public boolean inPack(Seat s) {
    // shortcut: only the PACK roles; dorky/puppy conditions come with the second block of roles
    return PACK.contains(s.role());
  }

  public long aliveInPack() {
    return seats.stream().filter(s -> s.alive() && inPack(s)).count();
  }

  public boolean isFirstNight() {
    return round == 1;
  }
}
