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
  void knightProtectingHimselfSavesHimFromTheMaul() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 2), act(1, ActionType.MAUL, 2)));

    assertTrue(r.deaths().isEmpty());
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

  // rule 39: a protection blocked last night still forbids the same seat tonight
  @Test
  void knightCannotRepeatProtectionThatWasBlockedLastNight() {
    Table t =
        table(
            NO_SETTINGS,
            List.of(protect(1, 2, 3, true)),
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3))));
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
  void seerOnHamsterKillsItAndGetsANotWolfInsight() {
    Table t = table(alive(1, Role.SEER), alive(2, Role.HAMSTER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.INVESTIGATE, 2)));

    assertEquals(Set.of(2), r.deaths());
    assertEquals(List.of(new Insight(1, 2, false)), r.insights());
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
  private static Seat deadAt(int number, Role role, Integer deathRound) {
    return new Seat(number, UUID.randomUUID(), role, false, deathRound);
  }


  // explorer, berserker, puppy, dorky

  @Test
  void exploreKillsThroughTheKnight() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.KNIGHT), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.EXPLORE, 3)));

    assertEquals(Set.of(3), r.deaths());
  }

  @Test
  void exploreDoesNotKillTheHamster() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.HAMSTER), alive(3, Role.FARMER));

    assertTrue(NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 2))).deaths().isEmpty());
  }

  @Test
  void exploreDoesNotKillTheHobbitWhileTwoPackMembersLive() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.WOLF), alive(3, Role.HOBBIT));

    assertTrue(NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 3))).deaths().isEmpty());
  }

  @Test
  void exploreIsUsedOnce() {
    List<PastAction> history = List.of(new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.EXPLORE, 3, false));
    Table t = table(NO_SETTINGS, history, alive(1, Role.EXPLORER), alive(2, Role.WOLF), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.EXPLORE, 3))));
    // as a plain wolf it can still maul
    assertEquals(Set.of(3), NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))).deaths());
  }

  @Test
  void exploreIgnoresTheIllusionist() {
    Table t = table(alive(1, Role.ILLUSIONIST), alive(2, Role.EXPLORER), alive(3, Role.FARMER), alive(4, Role.WOLF));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.BLOCK, 2), act(2, ActionType.EXPLORE, 3)));

    assertEquals(Set.of(3), r.deaths());
    assertTrue(r.actions().stream().anyMatch(a -> a.action().type() == ActionType.EXPLORE && !a.blocked()));
    assertTrue(r.toldBlocked().isEmpty());
    List<PastAction> history = List.of(new PastAction(2, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.EXPLORE, 3, false));
    Table next = new Table(3, t.seats(), history, NO_SETTINGS);
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(next, List.of(act(2, ActionType.EXPLORE, 3))));
  }

  @Test
  void blockedExplorerMaulHasNoEffect() {
    Table t = table(alive(1, Role.ILLUSIONIST), alive(2, Role.EXPLORER), alive(3, Role.FARMER), alive(4, Role.WOLF));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.BLOCK, 2), act(2, ActionType.MAUL, 3)));

    assertTrue(r.deaths().isEmpty());
    assertTrue(r.actions().stream().anyMatch(a -> a.action().type() == ActionType.MAUL && a.blocked()));
    assertEquals(Set.of(2), r.toldBlocked());
  }

  @Test
  void rageKillsTwoTargetsThroughTheKnightAndTheBerserkerDies() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.KNIGHT), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(
        act(2, ActionType.PROTECT, 3), act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 4)));

    assertEquals(Set.of(1, 3, 4), r.deaths());
  }

  @Test
  void blockedRageKillsNobodyAndIsConsumed() {
    Table t = table(alive(1, Role.ILLUSIONIST), alive(2, Role.BERSERKER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(
        act(1, ActionType.BLOCK, 2), act(2, ActionType.RAGE, 3), act(2, ActionType.RAGE, 4)));

    assertTrue(r.deaths().isEmpty());
    List<PastAction> history = List.of(new PastAction(2, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.RAGE, 3, true));
    Table next = new Table(3, t.seats(), history, NO_SETTINGS);
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(next, List.of(
        act(2, ActionType.RAGE, 3), act(2, ActionType.RAGE, 4))));
  }

  @Test
  void rageAndMaulTogetherAreRejected() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.FARMER), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(
        act(1, ActionType.MAUL, 2), act(1, ActionType.RAGE, 3))));
  }

  @Test
  void rageWithOneTargetIsRejected() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.FARMER), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 2))));
  }

  @Test
  void puppyFirstNightAloneSendsNothingAndTheNightIsValid() {
    Table t = new Table(1, List.of(alive(1, Role.PUPPY), alive(2, Role.FARMER)), List.of(), NO_SETTINGS);

    assertTrue(NightResolver.resolve(t, List.of()).deaths().isEmpty());
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2))));
  }

  @Test
  void puppyCannotBeMauled() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.PUPPY), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2))));
  }

  @Test
  void dorkyOutsideThePackMustPoint() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))));
    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.POINT, 1)));
    assertEquals(Set.of(3), r.deaths());
  }

  @Test
  void dorkyInThePackMauls() {
    List<PastAction> history = List.of(new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.POINT, 1, false));
    Table t = table(NO_SETTINGS, history, alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER));

    assertEquals(Set.of(3), NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3))).deaths());
  }

  // kamikaze

  @Test
  void kamikazeMauledTakesTheAttackerWithHim() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KAMIKAZE), alive(3, Role.FARMER));

    assertEquals(Set.of(1, 2), NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2))).deaths());
  }

  @Test
  void kamikazeShotBySheriffKillsOnlyTheSheriff() {
    Table t = table(alive(1, Role.SHERIFF), alive(2, Role.KAMIKAZE), alive(3, Role.WOLF), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.SHOT, 2), act(3, ActionType.MAUL, 4)));

    // a good kamikaze is not a wolf: the shot kills the sheriff, and the kamikaze survives (the maul kills the farmer)
    assertEquals(Set.of(1, 4), r.deaths());
  }

  @Test
  void kamikazeKilledTakesOnlyItsVisitors() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 3), r.deaths());
  }

  @Test
  void knightWhoVisitedTheKamikazeDies() {
    Table t = table(alive(1, Role.EXPLORER), alive(2, Role.KNIGHT), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.EXPLORE, 3)));

    // the explorer kills through the protection; the knight and the explorer visited him
    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  @Test
  void illusionistWhoBlockedTheKamikazeDiesWithHim() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.ILLUSIONIST), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.BLOCK, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  @Test
  void protectedAndMauledKamikazeSurvivesAndNobodyExplodes() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KNIGHT), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    assertTrue(NightResolver.resolve(t, List.of(act(2, ActionType.PROTECT, 3), act(1, ActionType.MAUL, 3))).deaths().isEmpty());
  }

  // seer and dorky

  @Test
  void seerSeesPuppyGoodOnTheFirstNightAloneAndWolfLater() {
    List<Seat> seats = List.of(deadAt(1, Role.WOLF, 1), alive(2, Role.PUPPY), alive(3, Role.SEER), alive(4, Role.FARMER));

    NightResult first = NightResolver.resolve(new Table(2, seats, List.of(), NO_SETTINGS), List.of(act(3, ActionType.INVESTIGATE, 2)));
    assertEquals(List.of(new Insight(3, 2, false)), first.insights());

    NightResult later = NightResolver.resolve(new Table(3, seats, List.of(), NO_SETTINGS),
        List.of(act(2, ActionType.MAUL, 4), act(3, ActionType.INVESTIGATE, 2)));
    assertEquals(List.of(new Insight(3, 2, true)), later.insights());
  }

  @Test
  void seerSeesDorkyOutsidePackGoodUnlessSettingIsOn() {
    List<Seat> seats = List.of(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.SEER), alive(4, Role.FARMER));
    List<Action> outside = List.of(act(3, ActionType.INVESTIGATE, 2), act(1, ActionType.MAUL, 4), act(2, ActionType.POINT, 1));

    // the dorky's own pointing at the wolf adds his answer (Insight(2, 1, true)) after the seer's
    assertEquals(List.of(new Insight(3, 2, false), new Insight(2, 1, true)),
        NightResolver.resolve(new Table(2, seats, List.of(), NO_SETTINGS), outside).insights());
    assertEquals(List.of(new Insight(3, 2, true), new Insight(2, 1, true)),
        NightResolver.resolve(new Table(2, seats, List.of(), EnumSet.of(GameSetting.DORKY_SEEN_AS_WOLF)), outside).insights());
  }

  @Test
  void seerSeesDorkyInThePackAsWolf() {
    List<PastAction> history = List.of(new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.POINT, 1, false));
    List<Seat> seats = List.of(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.SEER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(new Table(2, seats, history, NO_SETTINGS),
        List.of(act(3, ActionType.INVESTIGATE, 2), act(2, ActionType.MAUL, 4)));

    assertEquals(List.of(new Insight(3, 2, true)), r.insights());
  }

  // partial night (MASTER_FREE, timer expired): missing actions count as nothing

  @Test
  void partialNightWithoutSeerIsValid() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertEquals(Set.of(3), NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3)), false).deaths());
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))));
  }

  @Test
  void partialNightWithoutPackAttackIsValid() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.FARMER), alive(3, Role.FARMER));

    assertTrue(NightResolver.resolve(t, List.of(), false).deaths().isEmpty());
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of()));
  }

  @Test
  void partialNightStillRejectsTwoMauls() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.MAUL, 4)), false));
  }

  @Test
  void partialNightStillRejectsAnInvalidTarget() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2)), false));
  }

  @Test
  void partialNightStillRejectsASingleRage() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.FARMER), alive(3, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.RAGE, 2)), false));
  }

  // dorky answer (MASTER_FREE A): his pointing gives an insight unless he is blocked

  @Test
  void dorkyPointingAtWolfGetsWolfInsight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.POINT, 1)));

    assertEquals(List.of(new Insight(2, 1, true)), r.insights());
  }

  @Test
  void dorkyPointingAtPuppyGetsWolfInsight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER), alive(4, Role.PUPPY));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.POINT, 4)));

    assertEquals(List.of(new Insight(2, 4, true)), r.insights());
  }

  @Test
  void dorkyPointingAtFarmerGetsNotWolfInsight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3), act(2, ActionType.POINT, 4)));

    assertEquals(List.of(new Insight(2, 4, false)), r.insights());
  }

  @Test
  void blockedDorkyGetsNoInsight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER), alive(4, Role.ILLUSIONIST));

    NightResult r =
        NightResolver.resolve(t, List.of(act(4, ActionType.BLOCK, 2), act(1, ActionType.MAUL, 3), act(2, ActionType.POINT, 1)));

    assertTrue(r.insights().isEmpty());
  }
}
