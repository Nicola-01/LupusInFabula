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

class NightResolverTest {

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

  private static Action act(int actor, ActionType type, Integer target) {
    return new Action(actor, type, target);
  }

  private static PastAction protect(int round, int knight, int target, boolean blocked) {
    return new PastAction(round, GamePhase.NIGHT, GameSubPhase.NIGHT, knight, ActionType.PROTECT, target, blocked);
  }

  // illusionist

  @Test
  void illusionistBlocksSeerSoNoInsight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 4)));

    assertTrue(r.insights().isEmpty());
    assertEquals(Set.of(2), r.toldBlocked());
    assertTrue(r.actions().stream().anyMatch(a -> a.action().actor() == 2 && a.blocked()));
  }

  @Test
  void illusionistBlocksKnightSoMauledTargetDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(4), r.deaths());
  }

  @Test
  void toldBlockedIsEmptyWithIllusionistBlockSetting() {
    Table t =
        table(
            EnumSet.of(GameSetting.ILLUSIONIST_BLOCK),
            List.of(),
            alive(1, Role.WOLF),
            alive(2, Role.SEER),
            alive(3, Role.ILLUSIONIST),
            alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 4)));

    assertTrue(r.toldBlocked().isEmpty());
    assertTrue(r.insights().isEmpty());
  }

  // knight

  @Test
  void knightSavesTheMauledTarget() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void knightCannotProtectHimself() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 2), act(1, ActionType.MAUL, 3))));
  }

  @Test
  void knightCannotRepeatLastEffectiveProtection() {
    Table t =
        table(
            NO_SETTINGS,
            List.of(protect(1, 2, 3, false)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3))));
  }

  @Test
  void knightCanRepeatProtectionThatWasBlocked() {
    Table t =
        table(
            NO_SETTINGS,
            List.of(protect(1, 2, 3, true)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void knightOnHamsterKillsIt() {
    Table t = table(alive(1, Role.KNIGHT), alive(2, Role.HAMSTER), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.PROTECT, 2)));

    assertEquals(Set.of(2), r.deaths());
  }

  // pack

  @Test
  void mauledHamsterSurvives() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HAMSTER), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void hobbitIsImmuneWhileTwoPackMembersAreAlive() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.HOBBIT));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void hobbitDiesToTheLastPackMember() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HOBBIT));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2)));

    assertEquals(Set.of(2), r.deaths());
  }

  @Test
  void knightSavesHobbitFromTheLastPackMember() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.HOBBIT));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void packCannotMaulPackMember() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2))));
  }

  @Test
  void packSendsExactlyOneMaul() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.MAUL, 3))));
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of()));
  }

  // seer

  @Test
  void seerSeesWolfAndNotWolf() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.FARMER));

    NightResult wolf = NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 3)));
    NightResult farmer = NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 3), act(1, ActionType.MAUL, 2)));

    assertEquals(List.of(new Insight(2, 1, true)), wolf.insights());
    assertEquals(List.of(new Insight(2, 3, false)), farmer.insights());
  }

  @Test
  void seerSeesPuppyAsNotWolf() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.PUPPY), alive(3, Role.SEER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.INVESTIGATE, 2), act(1, ActionType.MAUL, 3)));

    assertEquals(List.of(new Insight(3, 2, false)), r.insights());
  }

  @Test
  void seerOnHamsterKillsItAndGetsNoInsight() {
    Table t = table(alive(1, Role.SEER), alive(2, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.INVESTIGATE, 2)));

    assertEquals(Set.of(2), r.deaths());
    assertTrue(r.insights().isEmpty());
  }

  // sheriff

  @Test
  void sheriffOnWolfKillsWolf() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.WOLF), alive(3, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.SHOT, 2), act(2, ActionType.MAUL, 3)));

    assertEquals(Set.of(2), r.deaths());
  }

  @Test
  void sheriffOnFarmerKillsSheriff() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.FARMER), alive(3, Role.WOLF), alive(4, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.SHOT, 2), act(3, ActionType.MAUL, 4)));

    assertEquals(Set.of(1), r.deaths());
  }

  @Test
  void sheriffOnNeutralKillsSheriff() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.ILLUSIONIST), alive(3, Role.WOLF), alive(4, Role.HAMSTER));

    NightResult r = NightResolver.resolve(
            t, List.of(act(1, ActionType.SHOT, 2), act(3, ActionType.MAUL, 4), act(2, ActionType.BLOCK, 4)));

    assertEquals(Set.of(1), r.deaths());
  }

  @Test
  void sheriffOnJesterKillsJester() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.JESTER), alive(3, Role.WOLF), alive(4, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.SHOT, 2), act(3, ActionType.MAUL, 4)));

    assertEquals(Set.of(2), r.deaths());
  }

  @Test
  void sheriffCanPass() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.WOLF), alive(3, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.SHOT, null), act(2, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void sheriffMaySendNothing() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.WOLF), alive(3, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
  }

  // medium

  @Test
  void mediumDoesNotActOnFirstNight() {
    Table t =
        new Table(
            1,
            List.of(alive(1, Role.MEDIUM), alive(2, Role.FARMER), dead(3, Role.FARMER)),
            List.of(),
            NO_SETTINGS);

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.LOOK, 3))));
  }

  @Test
  void mediumLooksAtDeadPlayer() {
    Table t = table(alive(1, Role.MEDIUM), alive(2, Role.FARMER), dead(3, Role.WOLF));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.LOOK, 3)));

    assertEquals(List.of(new Insight(1, 3, true)), r.insights());
  }

  @Test
  void mediumCannotLookAtAlivePlayer() {
    Table t = table(alive(1, Role.MEDIUM), alive(2, Role.FARMER), dead(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.LOOK, 2))));
  }

  // plague

  @Test
  void plagueAnointsTarget() {
    Table t = table(alive(1, Role.PLAGUE_SPREADER), alive(2, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.PLAGUE, 2)));

    assertEquals(2, r.anointed());
  }

  @Test
  void noAnointingMeansNull() {
    Table t = table(alive(1, Role.FARMER));

    assertNull(NightResolver.resolve(t, List.of()).anointed());
  }

  // validation

  @Test
  void missingActionIsRejected() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))));
  }

  @Test
  void actionFromDeadSeatIsRejected() {
    Table t = table(alive(1, Role.WOLF), dead(2, Role.SEER), alive(3, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.INVESTIGATE, 1))));
  }

  @Test
  void actionFromRoleWithoutPowerIsRejected() {
    Table t = table(alive(1, Role.FARMER), alive(2, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.PROTECT, 2))));
  }

  @Test
  void nullTargetIsRejectedWhenNotAllowed() {
    Table t = table(alive(1, Role.SEER), alive(2, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.INVESTIGATE, null))));
  }

  // a seat killed tonight still applies its action

  @Test
  void seatKilledTonightStillActs() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2), act(2, ActionType.INVESTIGATE, 1)));

    assertEquals(Set.of(2), r.deaths());
    assertEquals(List.of(new Insight(2, 1, true)), r.insights());
    assertFalse(r.toldBlocked().contains(2));
  }
}
