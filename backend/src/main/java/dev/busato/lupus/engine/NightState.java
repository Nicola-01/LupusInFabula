package dev.busato.lupus.engine;

import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** What happens during one night, in memory. Deaths are collected and applied at the end. */
public final class NightState {

  private final Set<Integer> blocked = new HashSet<>();
  private final Set<Integer> protectedSeats = new HashSet<>();
  private final Set<Integer> deaths = new TreeSet<>();
  private final Set<Integer> packKills = new HashSet<>();
  private final Set<Integer> defused = new HashSet<>();
  private final Set<Integer> invited = new HashSet<>();
  private final Set<Integer> out = new HashSet<>();
  private final Set<Integer> disguised = new HashSet<>();
  private final List<Insight> insights = new ArrayList<>();
  private Integer anointed;
  /** The seat the current action was sent to, before any swap: the insight names it. */
  private Integer chosen;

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

  /** The pack's attack (MAUL): no effect if protected, else as a strike. */
  public void maul(Table table, int target) {
    maul(table, target, false);
  }

  /** The pack's attack (MAUL); bomber = sent by a WOLF_BOMBER, so a kamikaze it kills does not explode. */
  public void maul(Table table, int target, boolean bomber) {
    if (isProtected(target)) return;
    if (bomber) defused.add(target);
    strike(table, target);
  }

  /**
   * An attack that ignores the knight (explorer's EXPLORE, berserker's RAGE): the hamster is immune,
   * and so is the hobbit while more than one pack member is alive. A kill is a pack kill.
   */
  public void strike(Table table, int target) {
    Role role = table.seat(target).role();
    if (role == Role.HAMSTER) return;
    if (role == Role.HOBBIT && table.aliveInPack() > 1) return;
    packKills.add(target);
    kill(target);
  }

  /** Unconditional death (sheriff, seer on hamster, knight on hamster, ...). */
  public void kill(int seat) {
    deaths.add(seat);
  }

  /** True if a pack attack (maul, explore, rage) killed this seat tonight. */
  public boolean isPackKilled(int seat) {
    return packKills.contains(seat);
  }

  /** True if the kamikaze's killer was a wolf bomber: the kamikaze does not explode. */
  public boolean isDefused(int seat) {
    return defused.contains(seat);
  }

  /** The innkeeper invited this seat: its actions have no effect and it is away tonight. */
  public void invite(int seat) {
    invited.add(seat);
  }

  public boolean isInvited(int seat) {
    return invited.contains(seat);
  }

  /** A harlot went out to visit: she is away for the rest of the night. */
  public void leave(int seat) {
    out.add(seat);
  }

  /** Away tonight: invited, or a harlot out visiting. Actions aimed at an away seat fail (NOBODY_HOME). */
  public boolean isAway(int seat) {
    return invited.contains(seat) || out.contains(seat);
  }

  /** The forger's disguise: the seer's answer about this seat is inverted tonight. */
  public void disguise(int seat) {
    disguised.add(seat);
  }

  public boolean isDisguised(int seat) {
    return disguised.contains(seat);
  }

  /** Sets the seat the next action was sent to (before any swap), so that insights name it. */
  public void choose(Integer seat) {
    chosen = seat;
  }

  /** Private answer to seer/medium, given in the morning. Names the chosen seat, not the landed one, when there is one. */
  public void insight(int seat, int target, boolean wolf) {
    insights.add(new Insight(seat, chosen == null ? target : chosen, wolf));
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
