package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NightBlockKnightTest {

  private static final Set<GameSetting> NO_SETTINGS = EnumSet.noneOf(GameSetting.class);

  private static Seat alive(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, true);
  }

  private static Seat dead(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, false);
  }

  /** A table on round 2 (not the first night) unless told otherwise. */
  private static Table table(Set<GameSetting> settings, List<PastAction> history, Seat... seats) {
    return new Table(2, List.of(seats), history, settings);
  }

  private static Table table(Seat... seats) {
    return table(NO_SETTINGS, List.of(), seats);
  }

  private static Table table(List<PastAction> history, Seat... seats) {
    return table(NO_SETTINGS, history, seats);
  }

  private static Table table(int round, List<PastAction> history, Seat... seats) {
    return new Table(round, List.of(seats), history, NO_SETTINGS);
  }

  private static Action act(int actor, ActionType type, Integer target) {
    return new Action(actor, type, target);
  }

  private static PastAction protect(int round, int knight, int target, boolean blocked) {
    return new PastAction(round, GamePhase.NIGHT, GameSubPhase.NIGHT, knight, ActionType.PROTECT, target, blocked);
  }

  private static PastAction point(int round, int dorky, int target) {
    return new PastAction(round, GamePhase.NIGHT, GameSubPhase.NIGHT, dorky, ActionType.POINT, target, false);
  }

  // illusionist

  // rule 43: a blocked sheriff's shot does nothing, the maul still happens
  @Test
  void blockedSheriffShootingAWolfKillsNobody() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SHERIFF), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.SHOT, 1), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(4), r.deaths());
    assertTrue(r.actions().stream().anyMatch(a -> a.action().actor() == 2 && a.action().type() == ActionType.SHOT && a.blocked()));
    assertEquals(Set.of(2), r.toldBlocked());
  }

  // rule 43: a blocked sheriff's shot on a farmer does nothing, the maul still kills its target
  @Test
  void blockedSheriffShootingAFarmerSurvives() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SHERIFF), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.SHOT, 5), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(4), r.deaths());
  }

  // rule 43: a blocked wolf attacker does not maul, so nobody dies
  @Test
  void blockingTheAttackerStopsTheMaul() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 1), act(1, ActionType.MAUL, 4)));

    assertTrue(r.deaths().isEmpty());
  }

  // rule 43: blocking a wolf that does not attack changes nothing, the other wolf's maul kills
  @Test
  void blockingANonAttackingWolfDoesNothing() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 1), act(2, ActionType.MAUL, 4)));

    assertEquals(Set.of(4), r.deaths());
  }

  // rule 40 (old bug B4): a dorky who joined the pack and is blocked does not maul
  @Test
  void blockingAJoinedDorkyWhoMaulsStopsTheMaul() {
    Table t =
        table(
            List.of(point(1, 2, 1)),
            alive(1, Role.WOLF),
            alive(2, Role.DORKY),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.MAUL, 4)));

    assertTrue(r.deaths().isEmpty());
  }

  // rule 40 (old bug B4): an explorer who is blocked does not explore/maul, so nobody dies
  @Test
  void blockingAnExplorerWhoMaulsStopsTheMaul() {
    Table t =
        table(
            alive(1, Role.EXPLORER),
            alive(2, Role.FARMER),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 1), act(1, ActionType.MAUL, 4)));

    assertTrue(r.deaths().isEmpty());
  }

  // rule 40: the puppy is in the pack once he may attack; a blocked puppy does not maul
  @Test
  void blockingThePuppyWhoMaulsStopsTheMaul() {
    Table t =
        table(
            3,
            List.of(),
            new Seat(1, UUID.randomUUID(), Role.WOLF, false, 1),
            alive(2, Role.PUPPY),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.MAUL, 4)));

    assertTrue(r.deaths().isEmpty());
  }

  // a blocked plague spreader anoints nobody
  @Test
  void blockedPlagueSpreaderAnointsNobody() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.PLAGUE_SPREADER),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.PLAGUE, 5), act(1, ActionType.MAUL, 4)));

    assertNull(r.anointed());
  }

  // a blocked medium gets no insight
  @Test
  void blockedMediumGetsNoInsight() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.MEDIUM),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            dead(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.LOOK, 5), act(1, ActionType.MAUL, 4)));

    assertTrue(r.insights().isEmpty());
  }

  // rule 43: the illusionist's block still counts after he dies tonight (killed by the maul later)
  @Test
  void illusionistKilledTonightStillBlocks() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(3), r.deaths());
    assertTrue(r.insights().isEmpty());
  }

  // rule 43: the illusionist cannot block himself nor a dead seat
  @Test
  void illusionistCannotBlockHimselfNorADeadSeat() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.FARMER),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            dead(5, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 3), act(1, ActionType.MAUL, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 5), act(1, ActionType.MAUL, 4))));
  }

  // rule 43: a blocked knight does not protect, so the hamster is not protected (and not killed)
  @Test
  void blockedKnightProtectingTheHamsterLeavesItAlive() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.HAMSTER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 5)));

    assertEquals(Set.of(5), r.deaths());
  }

  // rule 53: a blocked seat with no action of its own is still told it was blocked
  @Test
  void blockedSeatWithoutActionIsToldAnyway() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.FARMER), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(2), r.toldBlocked());
  }

  // rule 53 with ILLUSIONIST_BLOCK: the blocked seat is not told
  @Test
  void blockedSeatWithoutActionIsNotToldWithTheSetting() {
    Table t =
        table(
            EnumSet.of(GameSetting.ILLUSIONIST_BLOCK),
            List.of(),
            alive(1, Role.WOLF),
            alive(2, Role.FARMER),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(1, ActionType.MAUL, 4)));

    assertTrue(r.toldBlocked().isEmpty());
  }

  // knight

  // rule 39: the knight cannot protect the seat he protected last night, if that protection was blocked
  @Test
  void knightCannotRepeatAProtectionThatWasBlockedLastNight() {
    Table t =
        table(
            List.of(protect(1, 2, 4, true)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 3))));
  }

  // rule 39: an older protection does not matter, the knight may return to that seat
  @Test
  void knightMayReturnToASeatAfterANightOnAnother() {
    Table t =
        table(
            3,
            List.of(protect(1, 2, 4, false), protect(2, 2, 5, true)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(3), r.deaths());
  }

  // rule 39: after a night on another seat (unblocked), the knight may return to the earlier seat
  @Test
  void knightMayReturnAfterANightOnAnotherUnblocked() {
    Table t =
        table(
            3,
            List.of(protect(1, 2, 4, false), protect(2, 2, 5, false)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 4)));

    assertTrue(r.deaths().isEmpty());
  }

  // rule 7: the knight may protect himself
  @Test
  void knightCanProtectHimself() {
    Table t =
        table(
            2,
            List.of(),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER));

    ActionOption protectOption =
        ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()).stream()
            .filter(o -> o.type() == ActionType.PROTECT)
            .findFirst()
            .orElseThrow();

    assertEquals(List.of(1, 2, 3, 4), protectOption.targets());
  }

  // rule 39: after protecting himself, the knight may not protect himself the next night
  @Test
  void knightCannotProtectHimselfTwoNightsInARow() {
    Table t =
        table(
            2,
            List.of(protect(1, 2, 2, false)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER));

    ActionOption protectOption =
        ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()).stream()
            .filter(o -> o.type() == ActionType.PROTECT)
            .findFirst()
            .orElseThrow();

    assertEquals(List.of(1, 3, 4), protectOption.targets());
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 2), act(1, ActionType.MAUL, 3))));
  }

  // rule 39: the blocked target of last night is not offered to the knight
  @Test
  void knightOptionsExcludeLastNightsBlockedTarget() {
    Table t =
        table(
            List.of(protect(1, 2, 4, true)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    List<ActionOption> options = ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of());
    ActionOption protectOption =
        options.stream().filter(o -> o.type() == ActionType.PROTECT).findFirst().orElseThrow();

    assertFalse(protectOption.targets().contains(4));
    assertTrue(protectOption.targets().contains(3));
    assertTrue(protectOption.targets().contains(5));
  }

  // the knight's protection kills the hamster; the maul on it then changes nothing
  @Test
  void knightProtectingTheMauledHamsterKillsIt() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.HAMSTER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(3), r.deaths());
  }

  // rules 2, 7: an explorer ignores the knight's protection, so the hobbit of a lone pack dies
  @Test
  void exploreGoesThroughTheKnightOnTheHobbitOfALonePack() {
    Table t =
        table(
            alive(1, Role.EXPLORER),
            alive(2, Role.KNIGHT),
            alive(3, Role.HOBBIT),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.EXPLORE, 3)));

    assertEquals(Set.of(3), r.deaths());
  }

  // hobbit (rule 40): the pack is every wolf-aware seat, the puppy always included

  // rule 40: the puppy is part of the pack, so the hobbit is immune to the maul
  @Test
  void hobbitIsImmuneWhenAWolfAndThePuppyAreAlive() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.PUPPY),
            alive(3, Role.HOBBIT),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  // rule 40: a joined dorky and the puppy are two pack members, so the hobbit is immune
  @Test
  void hobbitIsImmuneWithAJoinedDorkyAndThePuppy() {
    Table t =
        table(
            List.of(point(1, 2, 1)),
            new Seat(1, UUID.randomUUID(), Role.WOLF, false, 1),
            alive(2, Role.DORKY),
            alive(3, Role.HOBBIT),
            alive(4, Role.PUPPY),
            alive(5, Role.FARMER),
            alive(6, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  // rules 2, 42: two pack members alive, the rage (a strike that ignores the knight) does not kill the hobbit
  @Test
  void hobbitIsImmuneToRageWithTwoPackMembers() {
    Table t =
        table(
            alive(1, Role.BERSERKER),
            alive(2, Role.WOLF),
            alive(3, Role.HOBBIT),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 4)));

    assertEquals(Set.of(1, 4), r.deaths());
  }

  // rule 40: two pack members alive, an explore does not kill the hobbit
  @Test
  void hobbitIsImmuneToExploreWithTwoPackMembers() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.WOLF), alive(3, Role.HOBBIT), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  // rule 40: a lone pack member kills the hobbit with an explore
  @Test
  void lonePackHobbitDiesToExplore() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.FARMER), alive(3, Role.HOBBIT), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 3)));

    assertEquals(Set.of(3), r.deaths());
  }

  // rule 40: a lone pack member kills the hobbit with a rage (the berserker dies too)
  @Test
  void lonePackHobbitDiesToRage() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.FARMER), alive(3, Role.HOBBIT), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 4)));

    assertEquals(Set.of(1, 3, 4), r.deaths());
  }

  // rule 40: the pack is counted at the start of the night, so a pack member killed tonight still protects the hobbit
  @Test
  void packIsCountedAtTheStartOfTheNight() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.BERSERKER),
            alive(3, Role.HOBBIT),
            alive(4, Role.SHERIFF),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(4, ActionType.SHOT, 1), act(2, ActionType.MAUL, 3)));

    assertEquals(Set.of(1), r.deaths());
  }

  // rule 40: dead wolves do not count for the hobbit, so the lone living wolf kills it
  @Test
  void deadWolvesDoNotCountForTheHobbit() {
    Table t =
        table(
            alive(1, Role.WOLF),
            new Seat(2, UUID.randomUUID(), Role.WOLF, false, 1),
            alive(3, Role.HOBBIT),
            alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(3), r.deaths());
  }

  // hamster

  // rule 42 (old bug B8): the hamster survives a rage, the berserker still dies with it
  @Test
  void rageOnTheHamsterSparesItButTheBerserkerDies() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.HAMSTER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 2), act(1, ActionType.RAGE, 3)));

    assertEquals(Set.of(1, 3), r.deaths());
  }

  // rule 22: the sheriff's shot kills the hamster
  @Test
  void sheriffKillsTheHamster() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SHERIFF), alive(3, Role.HAMSTER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.SHOT, 3), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(3, 4), r.deaths());
  }

  // the plague does not kill the hamster: it stays anointed and alive
  @Test
  void hamsterAnointedStaysAlive() {
    Table t =
        table(alive(1, Role.WOLF), alive(2, Role.PLAGUE_SPREADER), alive(3, Role.HAMSTER), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(2, ActionType.PLAGUE, 3), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(4), r.deaths());
    assertEquals(3, r.anointed());
  }

  // the protection and the investigation both reach the hamster: it dies once, the seer gets no insight
  @Test
  void hamsterProtectedAndInvestigatedDiesOnce() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.SEER),
            alive(4, Role.HAMSTER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(act(2, ActionType.PROTECT, 4), act(3, ActionType.INVESTIGATE, 4), act(1, ActionType.MAUL, 5)));

    assertEquals(Set.of(4, 5), r.deaths());
    assertEquals(List.of(new Insight(3, 4, false)), r.insights());
  }
}
