package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionType;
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

  /** Roles that are always in the pack: they see each other and maul together. */
  public static final Set<Role> CORE_PACK = EnumSet.of(Role.WOLF, Role.BERSERKER, Role.EXPLORER);

  /** The core pack and the puppy: the seats the dorky points at to join (rules.md 12, 19). */
  private static final Set<Role> WOLF_SIDE = EnumSet.of(Role.WOLF, Role.BERSERKER, Role.EXPLORER, Role.PUPPY);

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
        .map(s -> s.seat() == deadSeat ? new Seat(s.seat(), s.playerId(), s.role(), false, s.deathRound()) : s)
        .toList();
    List<PastAction> newHistory = new ArrayList<>(history);
    newHistory.add(extra);
    return new Table(round, changed, newHistory, settings);
  }

  /** Alive seats, by seat. */
  public List<Seat> alive() {
    return seats.stream().filter(Seat::alive).toList();
  }

  /**
   * True if the seat is in the wolf pack now. Computed from the seats and the history (rules.md 12,
   * D10): the core pack always is; the dorky and the puppy join under the rules below.
   */
  public boolean inPack(Seat s) {
    if (CORE_PACK.contains(s.role())) return true;
    if (s.role() == Role.DORKY) return dorkyJoined(s);
    if (s.role() == Role.PUPPY) return puppyJoined();
    return false;
  }

  /** The dorky joins if he ever pointed at a wolf-side seat (blocked pointings count), or if no wolf-side seat is alive. */
  private boolean dorkyJoined(Seat dorky) {
    boolean pointed = history.stream()
        .anyMatch(p -> p.actor() == dorky.seat()
            && p.type() == ActionType.POINT
            && p.target() != null
            && WOLF_SIDE.contains(seat(p.target()).role()));
    return pointed || seats.stream().noneMatch(s -> s.alive() && WOLF_SIDE.contains(s.role()));
  }

  /** The puppy joins if no other pack member is alive: the core pack, or the dorky if he joined. */
  private boolean puppyJoined() {
    return seats.stream().noneMatch(s -> s.alive() && isOtherPackMember(s));
  }

  /** Pack members other than the puppy: the core pack and a dorky that joined. */
  private boolean isOtherPackMember(Seat s) {
    return CORE_PACK.contains(s.role()) || (s.role() == Role.DORKY && dorkyJoined(s));
  }

  /**
   * True if the puppy may attack tonight: not before the second round after the death of the last
   * other pack member (rules.md 12, 18). A puppy who is never alone is in the pack and attacks as usual.
   */
  public boolean puppyMayAttack() {
    int lastDeath = 0;
    for (Seat s : seats) {
      if (s.deathRound() != null && isOtherPackMember(s)) {
        lastDeath = Math.max(lastDeath, s.deathRound());
      }
    }
    return round > 1 + lastDeath;
  }

  public long aliveInPack() {
    return seats.stream().filter(s -> s.alive() && inPack(s)).count();
  }

  public boolean isFirstNight() {
    return round == 1;
  }
}
