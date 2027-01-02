package dev.busato.lupus.engine;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionOutcome;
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
import java.util.stream.Collectors;

/** Resolves one night: validates all the actions, then applies them in a fixed order (rules.md section 5). */
public final class NightResolver {

  /**
   * BLOCK first (it decides who is blocked), SWAP next (it moves the targets), INVITE before the visits (it decides who is
   * away); POINT, LOOK, WATCH and TRACK read the result; the deaths come after all of them.
   */
  private static final List<ActionType> ORDER =
      List.of(
          ActionType.BLOCK,
          ActionType.SWAP,
          ActionType.INVITE,
          ActionType.VISIT,
          ActionType.DISGUISE,
          ActionType.PROTECT,
          ActionType.MAUL,
          ActionType.EXPLORE,
          ActionType.RAGE,
          ActionType.INVESTIGATE,
          ActionType.SHOT,
          ActionType.PLAGUE,
          ActionType.CHARM,
          ActionType.BET,
          ActionType.LOOK,
          ActionType.POINT,
          ActionType.SCAVENGE,
          ActionType.WATCH,
          ActionType.TRACK);

  /** Actions a swap does not move: the swap itself and the ones that read the result of the night. */
  private static final Set<ActionType> NOT_SWAPPED =
      EnumSet.of(ActionType.BLOCK, ActionType.SWAP, ActionType.POINT, ActionType.LOOK, ActionType.WATCH, ActionType.TRACK);

  /** Actions an invited seat cannot send: the block and the invitation happen before, and the swap is not stopped. */
  private static final Set<ActionType> NOT_STOPPED_BY_INVITE = EnumSet.of(ActionType.BLOCK, ActionType.SWAP, ActionType.INVITE);

  /** Actions that fail with NOBODY_HOME when they reach a seat that is away. */
  private static final Set<ActionType> NEEDS_HOME =
      EnumSet.of(
          ActionType.VISIT,
          ActionType.DISGUISE,
          ActionType.PROTECT,
          ActionType.MAUL,
          ActionType.EXPLORE,
          ActionType.RAGE,
          ActionType.INVESTIGATE,
          ActionType.SHOT,
          ActionType.PLAGUE,
          ActionType.CHARM);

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
    packDeaths(resolved, state);
    kamikazeExplosion(table, resolved, state);
    resolved = scoredByVultures(resolved, state);
    return new NightResult(
        List.copyOf(resolved), state.deaths(), state.insights(), state.anointed(), toldBlocked(table, actions, state));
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

  /** Each seat's actions, checked one seat at a time (see checkCount). */
  private static void checkOneActionPerSeat(Table table, Map<Integer, List<Action>> bySeat) {
    for (List<Action> sent : bySeat.values()) {
      checkCount(table, sent);
    }
  }

  /**
   * The actions of one seat against the number of targets its role takes (RoleBehavior.count): one action when count is 1,
   * the same type on count distinct targets when it is more. A single RAGE is left to checkAtMostOneAttack.
   */
  public static void checkCount(Table table, List<Action> sent) {
    Seat actor = findSeat(table, sent.get(0).actor());
    ActionType type = sent.get(0).type();
    int count = Roles.of(actor.role()).count(table, actor, type);
    if (sent.size() == 1) {
      if (count == 2 && type != ActionType.RAGE) {
        throw new InvalidActionException("Seat " + actor.seat() + " must choose " + count + " targets for " + type);
      }
      return;
    }
    boolean sameType = sent.stream().allMatch(a -> a.type() == type);
    boolean distinct = sent.stream().map(Action::target).distinct().count() == sent.size();
    if (!sameType || !distinct || sent.size() != count) {
      throw new InvalidActionException("Seat " + actor.seat() + " sent more than one action");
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

  /**
   * Applies every action in ORDER. A blocked action is kept in the result but not applied. The swap is read once the
   * blocks are applied (they come first in ORDER), so that the ferryman's block is known.
   */
  private static List<ResolvedAction> applyInOrder(Table table, List<Action> actions, NightState state) {
    List<Action> ordered = actions.stream().sorted(Comparator.comparingInt(a -> ORDER.indexOf(a.type()))).toList();
    List<ResolvedAction> resolved = new ArrayList<>();
    Map<Integer, Integer> swap = Map.of();
    boolean swapRead = false;
    for (Action action : ordered) {
      if (!swapRead && action.type() != ActionType.BLOCK) {
        swap = swapOf(actions, state);
        swapRead = true;
      }
      resolved.add(applyOne(table, action, swap, state));
    }
    return resolved;
  }

  /** One action: where it lands, whether it is blocked or stopped, and its effect if it has one. */
  private static ResolvedAction applyOne(Table table, Action action, Map<Integer, Integer> swap, NightState state) {
    Integer landed = landing(action, swap);
    Integer landedOn = Objects.equals(landed, action.target()) ? null : landed;
    // rules.md 12, regola 27: the exploration ignores the illusionist
    boolean blocked = action.type() != ActionType.EXPLORE && state.isBlocked(action.actor());
    ActionOutcome outcome = blocked ? null : outcomeOf(action, landed, state);
    if (!blocked && outcome == null) {
      Seat actor = findSeat(table, action.actor());
      state.choose(action.target());
      Roles.of(actor.role()).apply(table, actor, new Action(action.actor(), action.type(), landed), state);
    }
    return new ResolvedAction(action, blocked, landedOn, outcome);
  }

  /** The seat an action reaches after the swap (only the actions the swap moves change). */
  private static Integer landing(Action action, Map<Integer, Integer> swap) {
    if (action.target() == null || NOT_SWAPPED.contains(action.type())) return action.target();
    return swap.getOrDefault(action.target(), action.target());
  }

  /** The two seats the ferryman's two SWAP rows exchange; empty if there are not two, or if the ferryman is blocked. */
  private static Map<Integer, Integer> swapOf(List<Action> actions, NightState state) {
    List<Integer> targets =
        actions.stream()
            .filter(a -> a.type() == ActionType.SWAP && !state.isBlocked(a.actor()))
            .map(Action::target)
            .toList();
    if (targets.size() != 2) return Map.of();
    return Map.of(targets.get(0), targets.get(1), targets.get(1), targets.get(0));
  }

  /** NOBODY_HOME if the action reaches a seat that is away, INVITED if its actor was invited; null otherwise. */
  private static ActionOutcome outcomeOf(Action action, Integer landed, NightState state) {
    if (state.isInvited(action.actor()) && !NOT_STOPPED_BY_INVITE.contains(action.type())) return ActionOutcome.INVITED;
    if (landed != null && NEEDS_HOME.contains(action.type()) && state.isAway(landed)) return ActionOutcome.NOBODY_HOME;
    return null;
  }

  /** A pack attack that kills the innkeeper takes his invitee; one that kills the host of a harlot takes her too. */
  private static void packDeaths(List<ResolvedAction> resolved, NightState state) {
    for (ResolvedAction r : resolved) {
      Action a = r.action();
      if (r.blocked() || r.outcome() != null || r.landed() == null || r.landed() == a.actor()) continue;
      if (a.type() == ActionType.VISIT && state.isPackKilled(r.landed())) state.kill(a.actor());
      if (a.type() == ActionType.INVITE && state.isPackKilled(a.actor())) state.kill(r.landed());
    }
  }

  /** A vulture's SCAVENGE scores when its target died tonight and the vulture did not die tonight. */
  private static List<ResolvedAction> scoredByVultures(List<ResolvedAction> resolved, NightState state) {
    Set<Integer> deaths = state.deaths();
    return resolved.stream()
        .map(r -> scores(r, deaths)
            ? new ResolvedAction(r.action(), false, r.landedOn(), ActionOutcome.SCORED)
            : r)
        .toList();
  }

  private static boolean scores(ResolvedAction r, Set<Integer> deaths) {
    return r.action().type() == ActionType.SCAVENGE
        && !r.blocked()
        && r.outcome() == null
        && r.landed() != null
        && deaths.contains(r.landed())
        && !deaths.contains(r.action().actor());
  }

  /** The berserker dies with his rage, unless he was blocked (then the rage is only consumed). */
  private static void berserkerDeath(List<ResolvedAction> resolved, NightState state) {
    for (ResolvedAction r : resolved) {
      if (r.action().type() == ActionType.RAGE && !r.blocked() && r.outcome() != ActionOutcome.INVITED) {
        state.kill(r.action().actor());
      }
    }
  }

  /**
   * rules.md 12, regola 3: a kamikaze who died tonight (any cause) takes with him everyone who visited
   * him, even if protected. One level only: the visitors who die do not explode.
   */
  private static void kamikazeExplosion(Table table, List<ResolvedAction> resolved, NightState state) {
    List<Visits.Visit> visits = Visits.of(resolved);
    for (int dead : state.deaths()) {
      if (table.seat(dead).role() == Role.KAMIKAZE && !state.isDefused(dead)) {
        for (Visits.Visit visit : visits) {
          if (visit.house() == dead) state.kill(visit.visitor());
        }
      }
    }
  }

  /**
   * With ILLUSIONIST_BLOCK the blocked seats are not told (rules.md 12, regola 23); nor is an explorer who explored
   * (regola 27).
   */
  private static Set<Integer> toldBlocked(Table table, List<Action> actions, NightState state) {
    if (table.settings().contains(GameSetting.ILLUSIONIST_BLOCK)) return Set.of();
    Set<Integer> explorers =
        actions.stream().filter(a -> a.type() == ActionType.EXPLORE).map(Action::actor).collect(Collectors.toSet());
    return state.blocked().stream().filter(seat -> !explorers.contains(seat)).collect(Collectors.toSet());
  }

  private static long count(List<Action> actions, ActionType type) {
    return actions.stream().filter(a -> a.type() == type).count();
  }

  /** Null if there is no such seat. */
  private static Seat findSeat(Table table, int number) {
    return table.seats().stream().filter(s -> s.seat() == number).findFirst().orElse(null);
  }
}
