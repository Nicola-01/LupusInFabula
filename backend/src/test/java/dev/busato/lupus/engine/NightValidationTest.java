package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The night is refused (InvalidActionException) when a seat, a target or the pack's attack is wrong. */
class NightValidationTest {

  private static final Set<GameSetting> NO_SETTINGS = EnumSet.noneOf(GameSetting.class);

  private static Seat alive(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, true);
  }

  private static Seat dead(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, false);
  }

  /** A table on round 2 (not the first night) unless told otherwise. */
  private static Table table(List<PastAction> history, Seat... seats) {
    return new Table(2, List.of(seats), history, NO_SETTINGS);
  }

  private static Table table(Seat... seats) {
    return table(List.of(), seats);
  }

  private static Action act(int actor, ActionType type, Integer target) {
    return new Action(actor, type, target);
  }

  private static PastAction past(int round, int actor, ActionType type, int target, boolean blocked) {
    return new PastAction(round, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, type, target, blocked);
  }

  /** The base table: wolf 1, seer 2, knight 3, farmers 4 and 5. */
  private static Table base() {
    return table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.KNIGHT), alive(4, Role.FARMER), alive(5, Role.FARMER));
  }

  /** The valid night of the base table. */
  private static List<Action> validNight() {
    return List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5));
  }

  /** The valid night plus some extra actions. */
  private static List<Action> plus(List<Action> night, Action... extra) {
    List<Action> result = new ArrayList<>(night);
    result.addAll(List.of(extra));
    return result;
  }

  /** The base table of the rage tests: berserker 1, wolf 2, farmers 3, 4, 5. */
  private static Table berserkerTable() {
    return table(alive(1, Role.BERSERKER), alive(2, Role.WOLF), alive(3, Role.FARMER), alive(4, Role.FARMER), alive(5, Role.FARMER));
  }

  // one action per seat

  // old bug B9: the same action sent twice by the same seat is refused
  @Test
  void duplicateIdenticalActionThrows() {
    Table t = base();
    List<Action> night = plus(validNight(), act(2, ActionType.INVESTIGATE, 1));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, night));
  }

  // one seat sends one action (the berserker's two rages are the only exception)
  @Test
  void twoActionsOfTheSameSeatThrow() {
    Table t = base();
    List<Action> night = plus(validNight(), act(2, ActionType.INVESTIGATE, 4));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, night));
  }

  // a dead seat cannot act
  @Test
  void deadActorThrows() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), dead(3, Role.KNIGHT), alive(4, Role.FARMER), alive(5, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, validNight()));
  }

  // a role can send only its own night actions
  @Test
  void wrongTypeForTheRoleThrows() {
    Table t = base();

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 4), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(1, ActionType.SHOT, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.MAUL, 4), act(1, ActionType.MAUL, 5))));
  }

  // unknown seats, as actor or as target, are refused
  @Test
  void unknownActorOrTargetThrows() {
    Table t = base();

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(99, ActionType.MAUL, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 99), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5))));
  }

  // the pack's attack

  // the pack sends one maul, not one per wolf
  @Test
  void twoMaulsFromTwoWolvesThrow() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.FARMER), alive(4, Role.FARMER), alive(5, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.MAUL, 3))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.MAUL, 4))));
  }

  // a living wolf means the pack must attack
  @Test
  void noPackAttackThrows() {
    Table t = base();
    List<Action> night = List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, night));
  }

  // one attack only: a maul and an explore together are refused
  @Test
  void maulPlusExploreThrows() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.WOLF), alive(3, Role.FARMER), alive(4, Role.FARMER), alive(5, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 3), act(2, ActionType.MAUL, 4))));
  }

  // old bug B10: the berserker's rage combinations, in any order
  @Test
  void rageCombinationsThrow() {
    Table t = berserkerTable();

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3), act(1, ActionType.RAGE, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 4), act(2, ActionType.MAUL, 3))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 3))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 4), act(1, ActionType.RAGE, 5))));
    assertEquals(
        Set.of(1, 3, 4),
        NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 4))).deaths());
    assertEquals(
        Set.of(1, 3, 4),
        NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 4), act(1, ActionType.RAGE, 3))).deaths());
  }

  // powers used once per game

  // an explorer who already explored cannot explore again; the berserker who already raged cannot rage again
  @Test
  void usedPowersThrow() {
    Table explorer =
        table(
            List.of(past(1, 1, ActionType.EXPLORE, 2, true)),
            alive(1, Role.EXPLORER),
            alive(2, Role.FARMER),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER));

    assertThrows(
        InvalidActionException.class, () -> NightResolver.resolve(explorer, List.of(act(1, ActionType.EXPLORE, 2))));
    assertEquals(Set.of(2), NightResolver.resolve(explorer, List.of(act(1, ActionType.MAUL, 2))).deaths());

    Table berserker =
        table(
            List.of(past(1, 1, ActionType.RAGE, 2, true)),
            alive(1, Role.BERSERKER),
            alive(2, Role.FARMER),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(berserker, List.of(act(1, ActionType.RAGE, 2), act(1, ActionType.RAGE, 3))));
    assertEquals(Set.of(2), NightResolver.resolve(berserker, List.of(act(1, ActionType.MAUL, 2))).deaths());
  }

  // a plain wolf has no explore and no rage
  @Test
  void rageOrExploreFromAWolfThrows() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.FARMER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 2))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 2), act(1, ActionType.RAGE, 3))));
  }

  // targets

  // a seer cannot investigate himself, a sheriff cannot shoot himself, an illusionist cannot block himself
  @Test
  void selfTargetsThrow() {
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(base(), List.of(act(2, ActionType.INVESTIGATE, 2), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5))));

    Table sheriff =
        table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.KNIGHT), alive(4, Role.FARMER), alive(5, Role.FARMER), alive(6, Role.SHERIFF));
    assertThrows(
        InvalidActionException.class,
        () ->
            NightResolver.resolve(
                sheriff,
                List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5), act(6, ActionType.SHOT, 6))));

    Table illusionist =
        table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.KNIGHT), alive(4, Role.FARMER), alive(5, Role.FARMER), alive(6, Role.ILLUSIONIST));
    assertThrows(
        InvalidActionException.class,
        () ->
            NightResolver.resolve(
                illusionist,
                List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5), act(6, ActionType.BLOCK, 6))));
  }

  // the plague spreader may anoint himself
  @Test
  void plagueOnHimselfIsAllowed() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.PLAGUE_SPREADER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PLAGUE, 2), act(1, ActionType.MAUL, 3)));

    assertEquals(Integer.valueOf(2), r.anointed());
  }

  // the dead cannot be chosen as target, by any role
  @Test
  void deadTargetsThrow() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.KNIGHT), alive(4, Role.FARMER), dead(5, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 5), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 5), act(1, ActionType.MAUL, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5))));
  }

  // a null target is allowed only where the role may pass (the sheriff)
  @Test
  void nullTargetThrowsExceptForTheSheriff() {
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(base(), List.of(act(2, ActionType.INVESTIGATE, 1), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, null))));

    Table t = table(alive(1, Role.WOLF), alive(2, Role.SHERIFF), alive(3, Role.FARMER), alive(4, Role.FARMER));
    assertEquals(
        Set.of(3),
        NightResolver.resolve(t, List.of(act(2, ActionType.SHOT, null), act(1, ActionType.MAUL, 3))).deaths());
  }

  // the medium's first look is not on the first night
  @Test
  void lookOnTheFirstNightThrows() {
    Table first =
        new Table(
            1,
            List.of(alive(1, Role.WOLF), alive(2, Role.MEDIUM), alive(3, Role.FARMER), dead(4, Role.FARMER)),
            List.of(),
            NO_SETTINGS);

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(first, List.of(act(2, ActionType.LOOK, 4), act(1, ActionType.MAUL, 3))));
    assertEquals(Set.of(3), NightResolver.resolve(first, List.of(act(1, ActionType.MAUL, 3))).deaths());
  }

  // a pack member's target may be Giuda or an outside dorky, who is not in the pack
  @Test
  void packCanMaulGiudaAndAnOutsideDorky() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.GIUDA), alive(3, Role.DORKY), alive(4, Role.FARMER));

    assertEquals(
        Set.of(2),
        NightResolver.resolve(t, List.of(act(3, ActionType.POINT, 4), act(1, ActionType.MAUL, 2))).deaths());
    assertEquals(
        Set.of(3),
        NightResolver.resolve(t, List.of(act(3, ActionType.POINT, 4), act(1, ActionType.MAUL, 3))).deaths());
  }
}
