package dev.busato.lupus.engine;

import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** What happens during one night, in memory. Deaths are collected and applied at the end. */
public final class NightState {

  private final Set<Integer> blocked = new HashSet<>();
  private final Set<Integer> protectedSeats = new HashSet<>();
  private final Set<Integer> deaths = new TreeSet<>();
  private final Map<Integer, List<Integer>> visitors = new HashMap<>();
  private final List<Insight> insights = new ArrayList<>();
  private Integer anointed;

  public void block(int seat) {
    blocked.add(seat);
  }

  public boolean isBlocked(int seat) {
    return blocked.contains(seat);
  }

  public void protect(int seat) {
    protectedSeats.add(seat);
  }

  public boolean isProtected(int seat) {
    return protectedSeats.contains(seat);
  }

  /**
   * The pack's attack: no effect if protected, on the hamster, or on the hobbit while more than one
   * pack member is alive.
   */
  public void maul(Table table, int target) {
    Role role = table.seat(target).role();
    if (isProtected(target) || role == Role.HAMSTER) return;
    if (role == Role.HOBBIT && table.aliveInPack() > 1) return;
    kill(target);
  }

  /** Unconditional death (sheriff, seer on hamster, knight on hamster, ...). */
  public void kill(int seat) {
    deaths.add(seat);
  }

  /** Every applied action with a target is a visit (blocked actions too). */
  public void visit(int actor, int target) {
    visitors.computeIfAbsent(target, t -> new ArrayList<>()).add(actor);
  }

  /** Seats that visited tonight the given seat. */
  public List<Integer> visitorsOf(int target) {
    return List.copyOf(visitors.getOrDefault(target, List.of()));
  }

  /** Private answer to seer/medium, given in the morning. */
  public void insight(int seat, int target, boolean wolf) {
    insights.add(new Insight(seat, target, wolf));
  }

  public void anoint(int seat) {
    anointed = seat;
  }

  public Set<Integer> blocked() {
    return Set.copyOf(blocked);
  }

  public Set<Integer> deaths() {
    return Set.copyOf(deaths);
  }

  public List<Insight> insights() {
    return List.copyOf(insights);
  }

  /** Null if nobody was anointed tonight. */
  public Integer anointed() {
    return anointed;
  }
}
