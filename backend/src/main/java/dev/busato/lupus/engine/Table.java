package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionOutcome;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The game in memory: what the resolvers need, built by the service from the database. Immutable. */
public final class Table {

  /** Roles that are always in the pack: they see each other and maul together. */
  public static final Set<Role> CORE_PACK = EnumSet.of(Role.WOLF, Role.BERSERKER, Role.EXPLORER, Role.WOLF_BOMBER);

  /** The core pack and the puppy: the seats the dorky points at to join (rules.md 12, 19). */
  private static final Set<Role> WOLF_SIDE = EnumSet.of(Role.WOLF, Role.BERSERKER, Role.EXPLORER, Role.WOLF_BOMBER, Role.PUPPY);

  private final int round;
  private final List<Seat> seats;
  private final List<PastAction> history;
  private final Set<GameSetting> settings;
  /** The seat the hangman must see burnt (chosen at the start of the game); null if there is no hangman. */
  private final Integer hangmanTarget;

  public Table(int round, List<Seat> seats, List<PastAction> history, Set<GameSetting> settings) {
    this(round, seats, history, settings, null);
  }

  public Table(int round, List<Seat> seats, List<PastAction> history, Set<GameSetting> settings, Integer hangmanTarget) {
    this.round = round;
    this.hangmanTarget = hangmanTarget;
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

  /** The seat the hangman must see burnt, or null. */
  public Integer hangmanTarget() {
    return hangmanTarget;
  }

  /** Throws IllegalArgumentException if there is no such seat. */
  public Seat seat(int seat) {
    return seats.stream()
        .filter(s -> s.seat() == seat)
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("No seat " + seat));
  }

  /** A copy with one seat dead (in the round and subphase of extra) and one more history entry. Used to chain the plague. */
  public Table with(int deadSeat, PastAction extra) {
    List<Seat> changed = seats.stream()
        .map(s -> s.seat() == deadSeat ? new Seat(s.seat(), s.playerId(), s.role(), false, round, extra.subphase()) : s)
        .toList();
    List<PastAction> newHistory = new ArrayList<>(history);
    newHistory.add(extra);
    return new Table(round, changed, newHistory, settings, hangmanTarget);
  }

  /** Alive seats, by seat. */
  public List<Seat> alive() {
    return seats.stream().filter(Seat::alive).toList();
  }

  /**
   * True if the seat is in the wolf pack now. Computed from the seats and the history (rules.md 12,
   * D10): the core pack and the puppy always are; the dorky joins under the rule below.
   */
  public boolean inPack(Seat s) {
    if (CORE_PACK.contains(s.role()) || s.role() == Role.PUPPY) return true;
    return s.role() == Role.DORKY && dorkyJoined(s);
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

  /**
   * The pack at the start of the night of {@code round}, by seat: the seats alive then that are in the pack
   * (see {@link #inPack}, but as of that night). A seat that died in this round by day was alive that night.
   */
  public List<Seat> packAt(int round) {
    return seats.stream()
        .filter(s -> aliveAt(s, round) && (CORE_PACK.contains(s.role()) || s.role() == Role.PUPPY
            || (s.role() == Role.DORKY && dorkyJoinedAt(s, round))))
        .toList();
  }

  private static boolean aliveAt(Seat s, int round) {
    return s.deathRound() == null || s.deathRound() >= round;
  }

  /** The dorky joined before this night: he pointed at a wolf-side seat in an earlier round, or none was alive that night. */
  private boolean dorkyJoinedAt(Seat dorky, int round) {
    boolean pointed = history.stream()
        .anyMatch(p -> p.actor() == dorky.seat()
            && p.type() == ActionType.POINT
            && p.target() != null
            && p.round() < round
            && WOLF_SIDE.contains(seat(p.target()).role()));
    return pointed || seats.stream().noneMatch(s -> aliveAt(s, round) && WOLF_SIDE.contains(s.role()));
  }

  /** Pack members other than the puppy: the core pack and a dorky that joined. */
  private boolean isOtherPackMember(Seat s) {
    return CORE_PACK.contains(s.role()) || (s.role() == Role.DORKY && dorkyJoined(s));
  }

  /**
   * True if the puppy may attack tonight: only when no other pack member is alive, and not before the
   * second round after the death of the last one (rules.md 12, 18, 31).
   */
  public boolean puppyMayAttack() {
    if (seats.stream().anyMatch(s -> s.alive() && isOtherPackMember(s))) return false;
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

  /** The seats charmed by the piper: landed targets of his CHARM rows that were not blocked nor sent away. */
  public Set<Integer> charmed() {
    return history.stream()
        .filter(p -> p.type() == ActionType.CHARM && !p.blocked() && p.outcome() == null && p.landed() != null)
        .map(PastAction::landed)
        .collect(Collectors.toUnmodifiableSet());
  }

  /** The seat of the gambler's valid bet (the landed one of the first BET not blocked nor sent away), or null. */
  public Integer bet() {
    return history.stream()
        .filter(p -> p.type() == ActionType.BET && !p.blocked() && p.outcome() == null && p.landed() != null)
        .map(PastAction::landed)
        .findFirst()
        .orElse(null);
  }

  /** The vulture's points so far: its SCAVENGE rows that scored. */
  public long vulturePoints() {
    return history.stream()
        .filter(p -> p.type() == ActionType.SCAVENGE && p.outcome() == ActionOutcome.SCORED)
        .count();
  }

  /** The points that make the vulture win: 2 up to 8 seats, 3 from 9. */
  public long vulturePointsNeeded() {
    return seats.size() <= 8 ? 2 : 3;
  }
}
