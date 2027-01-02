package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionOutcome;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The night rules of the new roles: swap, invitation, harlot, disguise, bomber, vulture, watch and track, and the victories. */
class NewRolesNightTest {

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

  /** A night row of round 1 that was not blocked and had no outcome. */
  private static PastAction past(int actor, ActionType type, Integer target) {
    return new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, type, target, false);
  }

  private static PastAction scored(int round) {
    return new PastAction(round, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.SCAVENGE, 4, false, null, ActionOutcome.SCORED);
  }

  private static ResolvedAction row(NightResult r, ActionType type) {
    return r.actions().stream().filter(a -> a.action().type() == type).findFirst().orElseThrow();
  }

  // ferryman: the swap

  @Test
  void swapRedirectsTheMaulToTheOtherSeat() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.FERRYMAN), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.SWAP, 3), act(2, ActionType.SWAP, 4), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(4), r.deaths());
    ResolvedAction maul = row(r, ActionType.MAUL);
    assertEquals(3, maul.action().target());
    assertEquals(4, maul.landed());
    assertEquals(4, maul.landedOn());
  }

  @Test
  void swapOntoPackMemberKillsTheMember() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.FERRYMAN), alive(3, Role.FARMER), alive(4, Role.WOLF));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.SWAP, 3), act(2, ActionType.SWAP, 4), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(4), r.deaths());
  }

  @Test
  void seerAnswersTheLandedSeatUnderTheChosenName() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.SEER),
            alive(3, Role.FERRYMAN),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.INVESTIGATE, 1),
                act(3, ActionType.SWAP, 1),
                act(3, ActionType.SWAP, 4),
                act(1, ActionType.MAUL, 5)));

    // the seer asked about 1 and got the answer of 4 (a farmer): no wolf
    assertEquals(List.of(new Insight(2, 1, false)), r.insights());
  }

  @Test
  void swapOnItselfMakesTheHarlotStayHome() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HARLOT), alive(3, Role.FERRYMAN), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.SWAP, 2), act(3, ActionType.SWAP, 4), act(2, ActionType.VISIT, 4), act(1, ActionType.MAUL, 3)));

    // the harlot aimed at 4, the swap (2 and 4) puts her on her own house: no visit, no outcome, no death
    assertEquals(Set.of(3), r.deaths());
    assertEquals(2, row(r, ActionType.VISIT).landed());
    assertNull(row(r, ActionType.VISIT).outcome());
  }

  // forger

  @Test
  void disguiseInvertsTheSeersAnswer() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.FORGER), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t, List.of(act(3, ActionType.DISGUISE, 1), act(2, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 4)));

    assertEquals(List.of(new Insight(2, 1, false)), r.insights());
  }

  // harlot and innkeeper

  @Test
  void harlotVisitingAnEmptyHouseIsNobodyHome() {
    Table t = table(alive(1, Role.HARLOT), alive(2, Role.FARMER), alive(3, Role.INNKEEPER), alive(4, Role.WOLF), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(3, ActionType.INVITE, 2), act(1, ActionType.VISIT, 2), act(4, ActionType.MAUL, 5)));

    assertEquals(ActionOutcome.NOBODY_HOME, row(r, ActionType.VISIT).outcome());
    assertFalse(r.deaths().contains(1));
  }

  @Test
  void invitedSeerGetsNoAnswerAndIsInvited() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.INNKEEPER), alive(4, Role.FARMER), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(3, ActionType.INVITE, 2), act(2, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 4)));

    assertEquals(ActionOutcome.INVITED, row(r, ActionType.INVESTIGATE).outcome());
    assertTrue(r.insights().isEmpty());
  }

  @Test
  void harlotKilledWithHostDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HARLOT), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.VISIT, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(2, 3), r.deaths());
  }

  @Test
  void harlotWithProtectedHostSurvives() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HARLOT), alive(3, Role.KNIGHT), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(2, ActionType.VISIT, 4), act(3, ActionType.PROTECT, 4), act(1, ActionType.MAUL, 4)));

    assertTrue(r.deaths().isEmpty());
  }

  @Test
  void harlotVisitingThePackDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HARLOT), alive(3, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.VISIT, 1), act(1, ActionType.MAUL, 3)));

    assertTrue(r.deaths().contains(2));
  }

  @Test
  void blockedHarlotStaysHomeAndDoesNotVisit() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.HARLOT), alive(3, Role.ILLUSIONIST), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.BLOCK, 2), act(2, ActionType.VISIT, 1), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(4), r.deaths());
    assertTrue(row(r, ActionType.VISIT).blocked());
  }

  @Test
  void invitedFarmerDiesWhenTheInnkeeperIsKilledByThePack() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.INNKEEPER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.INVITE, 3), act(1, ActionType.MAUL, 2)));

    assertEquals(Set.of(2, 3), r.deaths());
  }

  @Test
  void innkeeperCannotNotTheSameAsYesterday() {
    Table t =
        new Table(
            2,
            List.of(alive(1, Role.FARMER), alive(2, Role.INNKEEPER), alive(3, Role.FARMER), alive(4, Role.FARMER)),
            List.of(past(2, ActionType.INVITE, 3)),
            NO_SETTINGS);

    assertEquals(List.of(1, 4), Roles.of(Role.INNKEEPER).targets(t, t.seat(2), ActionType.INVITE));
  }

  @Test
  void harlotCannotVisitTheSameAsYesterday() {
    Table t =
        new Table(
            2,
            List.of(alive(1, Role.WOLF), alive(2, Role.HARLOT), alive(3, Role.FARMER), alive(4, Role.FARMER)),
            List.of(past(2, ActionType.VISIT, 3)),
            NO_SETTINGS);

    assertEquals(List.of(1, 4), Roles.of(Role.HARLOT).targets(t, t.seat(2), ActionType.VISIT));
  }

  // wolf bomber and kamikaze

  @Test
  void bomberMaulDefusesTheKamikaze() {
    Table t = table(alive(1, Role.WOLF_BOMBER), alive(2, Role.KAMIKAZE), alive(3, Role.SEER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.INVESTIGATE, 2), act(1, ActionType.MAUL, 2)));

    assertEquals(Set.of(2), r.deaths());
  }

  @Test
  void normalWolfMaulMakesTheKamikazeExplode() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.KAMIKAZE), alive(3, Role.SEER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.INVESTIGATE, 2), act(1, ActionType.MAUL, 2)));

    // the wolf's maul is a visit too: it dies in the blast with the seer
    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  // vulture

  @Test
  void vultureScoresWhenItsTargetDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.VULTURE), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.SCAVENGE, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(ActionOutcome.SCORED, row(r, ActionType.SCAVENGE).outcome());
  }

  @Test
  void vultureDoesNotScoreIfItDiesTonight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.VULTURE), alive(3, Role.SHERIFF), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(3, ActionType.SHOT, 2), act(2, ActionType.SCAVENGE, 4), act(1, ActionType.MAUL, 4)));

    assertTrue(r.deaths().contains(2));
    assertNull(row(r, ActionType.SCAVENGE).outcome());
  }

  // visits: watchman and tracker

  @Test
  void watchmanSeesTheVisitorsOfTheHouseAndNotHimself() {
    Table t =
        table(alive(1, Role.WATCHMAN), alive(2, Role.FARMER), alive(3, Role.SEER), alive(4, Role.WOLF), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(1, ActionType.WATCH, 2), act(3, ActionType.INVESTIGATE, 2), act(4, ActionType.MAUL, 5)));

    assertEquals(List.of(3), Visits.visitorsOf(r.actions(), 2, 1));
  }

  @Test
  void watchmanSeesTheInnkeeperVisitorsAsTheInvitee() {
    Table t =
        table(alive(1, Role.WATCHMAN), alive(2, Role.INNKEEPER), alive(3, Role.FARMER), alive(4, Role.WOLF), alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(1, ActionType.WATCH, 2), act(2, ActionType.INVITE, 3), act(4, ActionType.MAUL, 5)));

    assertEquals(List.of(3), Visits.visitorsOf(r.actions(), 2, 1));
  }

  @Test
  void trackerSeesTheHousesTheTrackedSeatWentTo() {
    Table t = table(alive(1, Role.TRACKER), alive(2, Role.WOLF), alive(3, Role.FARMER), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.TRACK, 2), act(2, ActionType.MAUL, 4)));

    assertEquals(List.of(4), Visits.housesOf(r.actions(), 2));
  }

  // validation: two targets

  @Test
  void ferrymanNeedsTwoDifferentTargets() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.FERRYMAN), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.SWAP, 3), act(2, ActionType.SWAP, 3), act(1, ActionType.MAUL, 4))));
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.SWAP, 3), act(1, ActionType.MAUL, 4))));
  }

  @Test
  void piperFromEightPlayersCharmsTwo() {
    Table t =
        table(
            alive(1, Role.PIPER),
            alive(2, Role.WOLF),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER),
            alive(6, Role.FARMER),
            alive(7, Role.FARMER),
            alive(8, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(1, ActionType.CHARM, 3), act(2, ActionType.MAUL, 4))));
    assertNotNull(
        NightResolver.resolve(t, List.of(act(1, ActionType.CHARM, 3), act(1, ActionType.CHARM, 4), act(2, ActionType.MAUL, 5))));
  }

  @Test
  void berserkerAndFerrymanCountTheirTargets() {
    Table t = table(alive(1, Role.BERSERKER), alive(2, Role.FERRYMAN), alive(3, Role.FARMER));

    assertEquals(2, Roles.of(Role.BERSERKER).count(t, t.seat(1), ActionType.RAGE));
    assertEquals(1, Roles.of(Role.BERSERKER).count(t, t.seat(1), ActionType.MAUL));
    assertEquals(2, Roles.of(Role.FERRYMAN).count(t, t.seat(2), ActionType.SWAP));
  }

  // victories

  @Test
  void hangmanWinsWhenHisTargetIsBurnt() {
    Table t =
        new Table(
            2,
            List.of(alive(1, Role.HANGMAN), dead(2, Role.FARMER), alive(3, Role.WOLF), alive(4, Role.FARMER)),
            List.of(),
            NO_SETTINGS,
            2);

    assertEquals(Optional.of(WinFaction.HANGMAN), VictoryChecker.check(t, 2));
  }

  @Test
  void hangmanWinsWhenHeIsBurntAndHisTargetIsDead() {
    Table t =
        new Table(
            2,
            List.of(dead(1, Role.HANGMAN), dead(2, Role.FARMER), alive(3, Role.WOLF), alive(4, Role.FARMER)),
            List.of(),
            NO_SETTINGS,
            2);

    assertEquals(Optional.of(WinFaction.HANGMAN), VictoryChecker.check(t, 1));
  }

  @Test
  void vultureWinsWithTwoPointsUpToEightSeatsAndWithThreeFromNine() {
    Table small =
        new Table(
            3,
            List.of(alive(1, Role.VULTURE), alive(2, Role.FARMER), alive(3, Role.WOLF), alive(4, Role.FARMER), alive(5, Role.FARMER)),
            List.of(scored(1), scored(2)),
            NO_SETTINGS);
    assertEquals(Optional.of(WinFaction.VULTURE), VictoryChecker.check(small, null));

    List<Seat> nine = new java.util.ArrayList<>();
    nine.add(alive(1, Role.VULTURE));
    for (int n = 2; n <= 8; n++) nine.add(alive(n, Role.FARMER));
    nine.add(alive(9, Role.WOLF));
    Table two = new Table(3, nine, List.of(scored(1), scored(2)), NO_SETTINGS);
    assertEquals(Optional.empty(), VictoryChecker.check(two, null));
    Table three = new Table(4, nine, List.of(scored(1), scored(2), scored(3)), NO_SETTINGS);
    assertEquals(Optional.of(WinFaction.VULTURE), VictoryChecker.check(three, null));
  }

  @Test
  void piperWinsWhenEveryOtherLivingSeatIsCharmed() {
    List<PastAction> history =
        List.of(past(1, ActionType.CHARM, 2), past(1, ActionType.CHARM, 3), past(1, ActionType.CHARM, 4));
    Table t =
        new Table(
            2,
            List.of(alive(1, Role.PIPER), alive(2, Role.FARMER), alive(3, Role.FARMER), alive(4, Role.WOLF)),
            history,
            NO_SETTINGS);

    assertEquals(Optional.of(WinFaction.PIPER), VictoryChecker.check(t, null));
  }

  @Test
  void blockedCharmDoesNotCount() {
    List<PastAction> history =
        List.of(
            past(1, ActionType.CHARM, 2),
            new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.CHARM, 3, true));
    Table t =
        new Table(
            2,
            List.of(alive(1, Role.PIPER), alive(2, Role.FARMER), alive(3, Role.FARMER), alive(4, Role.WOLF)),
            history,
            NO_SETTINGS);

    assertFalse(VictoryChecker.check(t, null).equals(Optional.of(WinFaction.PIPER)));
  }

  @Test
  void gamblerWinsWhenFarmersWouldWinAndTheBetIsAliveEvenIfHeIsDead() {
    List<PastAction> history = List.of(past(1, ActionType.BET, 3));
    Table t = new Table(2, List.of(dead(1, Role.GAMBLER), dead(2, Role.WOLF), alive(3, Role.FARMER), alive(4, Role.FARMER)), history, NO_SETTINGS);

    assertEquals(Optional.of(WinFaction.GAMBLER), VictoryChecker.check(t, null));
  }

  @Test
  void deadBetLetsTheFarmersWin() {
    List<PastAction> history = List.of(past(1, ActionType.BET, 3));
    Table t = new Table(2, List.of(alive(1, Role.GAMBLER), dead(2, Role.WOLF), dead(3, Role.FARMER), alive(4, Role.FARMER)), history, NO_SETTINGS);

    assertEquals(Optional.of(WinFaction.FARMERS), VictoryChecker.check(t, null));
  }

  @Test
  void hamsterBeatsTheGambler() {
    List<PastAction> history = List.of(past(1, ActionType.BET, 3));
    Table t = new Table(2, List.of(alive(1, Role.GAMBLER), dead(2, Role.WOLF), alive(3, Role.HAMSTER), alive(4, Role.FARMER)), history, NO_SETTINGS);

    assertEquals(Optional.of(WinFaction.HAMSTER), VictoryChecker.check(t, null));
  }

  @Test
  void vultureAndJesterBeatTheGambler() {
    List<PastAction> history = List.of(past(1, ActionType.BET, 4), scored(1), scored(2));
    Table vulture = new Table(3, List.of(alive(1, Role.VULTURE), alive(2, Role.GAMBLER), dead(3, Role.WOLF), alive(4, Role.FARMER)), history, NO_SETTINGS);
    assertEquals(Optional.of(WinFaction.VULTURE), VictoryChecker.check(vulture, null));

    Table jester = new Table(2, List.of(alive(1, Role.GAMBLER), dead(2, Role.JESTER), alive(3, Role.WOLF), alive(4, Role.FARMER)), List.of(past(1, ActionType.BET, 4)), NO_SETTINGS);
    assertEquals(Optional.of(WinFaction.JESTER), VictoryChecker.check(jester, 2));
  }

  @Test
  void gamblerWithBetBeatsTheWolvesOnlyWhenTheyWouldWin() {
    List<PastAction> history = List.of(past(1, ActionType.BET, 4));
    Table t = new Table(2, List.of(alive(1, Role.GAMBLER), alive(2, Role.WOLF), alive(3, Role.WOLF), alive(4, Role.FARMER)), history, NO_SETTINGS);

    // two wolves against one other: the wolves would win, the gambler's farmer is alive
    assertEquals(WinFaction.GAMBLER, VictoryChecker.withGambler(t, WinFaction.WOLVES));
    assertEquals(WinFaction.HAMSTER, VictoryChecker.withGambler(t, WinFaction.HAMSTER));
  }

  @Test
  void gamblerBetsOnlyWhileHeHasNoValidBet() {
    Table t = table(List.of(past(2, ActionType.BET, 3)), alive(1, Role.GAMBLER), alive(2, Role.WOLF), alive(3, Role.FARMER));

    assertTrue(Roles.of(Role.GAMBLER).nightActions(t, t.seat(1)).isEmpty());
  }

  // innkeeper: nobody left to invite

  @Test
  void innkeeperWithNobodyToInviteSendsNothing() {
    // seat 2 was invited yesterday and seat 3 is dead: the only other living seat may not be invited again
    Table t =
        table(
            List.of(past(1, ActionType.INVITE, 2)),
            alive(1, Role.INNKEEPER),
            alive(2, Role.FARMER),
            dead(3, Role.FARMER));

    assertEquals(Set.of(), Roles.of(Role.INNKEEPER).nightActions(t, t.seat(1)));
  }
}
