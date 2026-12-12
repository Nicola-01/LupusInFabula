package dev.busato.lupus.engine;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Resolves one night: validates all the actions, then applies them in a fixed order (rules.md section 5). */
public final class NightResolver {

  /** BLOCK first (it decides who is blocked), then the effects; POINT last (it has no effect). */
  private static final List<ActionType> ORDER =
      List.of(
          ActionType.BLOCK,
          ActionType.PROTECT,
          ActionType.MAUL,
          ActionType.EXPLORE,
          ActionType.RAGE,
          ActionType.INVESTIGATE,
          ActionType.SHOT,
          ActionType.PLAGUE,
          ActionType.LOOK,
          ActionType.POINT);

  /** The pack's attacks: the pack sends exactly one of them per night (MAUL, EXPLORE, or two RAGE). */
  private static final Set<ActionType> PACK_ATTACKS = EnumSet.of(ActionType.MAUL, ActionType.EXPLORE, ActionType.RAGE);

  private NightResolver() {}

  /** Validates the whole night (master mode: all actions in one request), then applies it. */
  public static NightResult resolve(Table table, List<Action> actions) {
    return resolve(table, actions, true);
  }

  /**
   * complete = every expected action was sent. False = the timer expired (MASTER_FREE): missing actions
   * count as nothing, so a missing seer or a pack that did not attack is valid.
   */
  public static NightResult resolve(Table table, List<Action> actions, boolean complete) {
    validate(table, actions, complete);
    NightState state = new NightState();
    List<ResolvedAction> resolved = applyInOrder(table, actions, state);
    berserkerDeath(resolved, state);
    kamikazeExplosion(table, state);
    return new NightResult(
        List.copyOf(resolved), state.deaths(), state.insights(), state.anointed(), toldBlocked(table, state));
  }

  /** Checks the whole night before anything is applied, so a bad request changes nothing. */
  private static void validate(Table table, List<Action> actions, boolean complete) {
    Map<Integer, List<Action>> bySeat = new HashMap<>();
    for (Action action : actions) {
      checkAction(table, action);
      bySeat.computeIfAbsent(action.actor(), s -> new ArrayList<>()).add(action);
    }
    checkOneActionPerSeat(table, bySeat);
    checkAtMostOneAttack(actions);
    if (complete) {
      checkPackSentAttack(table, actions);
      checkRequiredActions(table, bySeat);
    }
  }

  /** One action: the actor is alive, the role may send it tonight, and the target (if any) is allowed. Public for MASTER_FREE, which checks each confirmation alone. */
  public static void checkAction(Table table, Action action) {
    Seat actor = checkActor(table, action.actor());
    RoleBehavior behavior = Roles.of(actor.role());
    if (!behavior.nightActions(table, actor).contains(action.type())) {
      throw new InvalidActionException("Role " + actor.role() + " cannot send " + action.type() + " tonight");
    }
    checkTarget(actor, behavior, table, action);
  }

  /** The seat exists and is alive. */
  private static Seat checkActor(Table table, int number) {
    Seat actor = findSeat(table, number);
    if (actor == null) {
      throw new InvalidActionException("No seat " + number);
    }
    if (!actor.alive()) {
      throw new InvalidActionException("Seat " + actor.seat() + " is dead and cannot act");
    }
    return actor;
  }

  /** A null target only where the role may pass; otherwise the target must be one the role allows. */
  private static void checkTarget(Seat actor, RoleBehavior behavior, Table table, Action action) {
    if (action.target() == null) {
      if (!behavior.mayPass(action.type())) {
        throw new InvalidActionException("Seat " + actor.seat() + " must choose a target");
      }
      return;
    }
    if (findSeat(table, action.target()) == null) {
      throw new InvalidActionException("No seat " + action.target());
    }
    behavior.validate(table, actor, action);
  }

  /** One action per seat, except the berserker's two rages on two distinct targets. */
  private static void checkOneActionPerSeat(Table table, Map<Integer, List<Action>> bySeat) {
    for (List<Action> sent : bySeat.values()) {
      if (sent.size() == 1) continue;
      Seat actor = findSeat(table, sent.get(0).actor());
      boolean twoRages =
          actor.role() == Role.BERSERKER
              && sent.size() == 2
              && sent.stream().allMatch(a -> a.type() == ActionType.RAGE)
              && !Objects.equals(sent.get(0).target(), sent.get(1).target());
      if (!twoRages) {
        throw new InvalidActionException("Seat " + actor.seat() + " sent more than one action");
      }
    }
  }

  /** The pack sends no attack, or exactly one: a maul, an explore or two rages (never a mix). */
  public static void checkAtMostOneAttack(List<Action> actions) {
    long mauls = count(actions, ActionType.MAUL);
    long explores = count(actions, ActionType.EXPLORE);
    long rages = count(actions, ActionType.RAGE);
    boolean none = mauls == 0 && explores == 0 && rages == 0;
    boolean oneAttack =
        (mauls == 1 && explores == 0 && rages == 0)
            || (mauls == 0 && explores == 1 && rages == 0)
            || (mauls == 0 && explores == 0 && rages == 2);
    if (!none && !oneAttack) {
      throw new InvalidActionException("The pack can send only one attack: one maul, one explore or two rages");
    }
  }

  /** If an alive pack member can attack, the complete night must include the pack's attack. */
  private static void checkPackSentAttack(Table table, List<Action> actions) {
    if (packMayAttack(table) && actions.stream().noneMatch(a -> PACK_ATTACKS.contains(a.type()))) {
      throw new InvalidActionException("The pack must send one attack: one maul, one explore or two rages");
    }
  }

  /** True if an alive pack member can attack tonight: then the pack must agree on one attack (rules.md MASTER_FREE B). */
  public static boolean packMayAttack(Table table) {
    return table.alive().stream()
        .filter(table::inPack)
        .anyMatch(s -> Roles.of(s.role()).nightActions(table, s).stream().anyMatch(PACK_ATTACKS::contains));
  }

  /** Non-pack seats with an action that cannot be passed must send it (the sheriff may send nothing). */
  private static void checkRequiredActions(Table table, Map<Integer, List<Action>> bySeat) {
    for (Seat seat : table.alive()) {
      if (table.inPack(seat)) continue;
      RoleBehavior behavior = Roles.of(seat.role());
      boolean required = behavior.nightActions(table, seat).stream().anyMatch(type -> !behavior.mayPass(type));
      if (required && !bySeat.containsKey(seat.seat())) {
        throw new InvalidActionException("Seat " + seat.seat() + " must send its night action");
      }
    }
  }

  /** Applies every action in ORDER. A blocked action is kept in the result but not applied; its visit still counts. */
  private static List<ResolvedAction> applyInOrder(Table table, List<Action> actions, NightState state) {
    List<Action> ordered = actions.stream().sorted(Comparator.comparingInt(a -> ORDER.indexOf(a.type()))).toList();
    List<ResolvedAction> resolved = new ArrayList<>();
    for (Action action : ordered) {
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
    return resolved;
  }

  /** The berserker dies with his rage, unless he was blocked (then the rage is only consumed). */
  private static void berserkerDeath(List<ResolvedAction> resolved, NightState state) {
    for (ResolvedAction r : resolved) {
      if (r.action().type() == ActionType.RAGE && !r.blocked()) {
        state.kill(r.action().actor());
      }
    }
  }

  /**
   * rules.md 12, regola 3: a kamikaze who died tonight (any cause) takes with him everyone who visited
   * him, even if protected. One level only: the visitors who die do not explode.
   */
  private static void kamikazeExplosion(Table table, NightState state) {
    for (int dead : state.deaths()) {
      if (table.seat(dead).role() == Role.KAMIKAZE) {
        for (int visitor : state.visitorsOf(dead)) {
          state.kill(visitor);
        }
      }
    }
  }

  /** With ILLUSIONIST_BLOCK the blocked seats are not told (rules.md 12, regola 23). */
  private static Set<Integer> toldBlocked(Table table, NightState state) {
    return table.settings().contains(GameSetting.ILLUSIONIST_BLOCK) ? Set.of() : state.blocked();
  }

  private static long count(List<Action> actions, ActionType type) {
    return actions.stream().filter(a -> a.type() == type).count();
  }

  /** Null if there is no such seat. */
  private static Seat findSeat(Table table, int number) {
    return table.seats().stream().filter(s -> s.seat() == number).findFirst().orElse(null);
  }
}
