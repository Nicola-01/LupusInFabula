package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

/** The plague of the day (rule 10 chain, rule 47) and the EXTRA step (Sam's revenge, the carpenter). */
class DayPlagueExtraTest {

  /** Default table T6: seat 1 is the spreader, 2..6 farmers. */
  private static final Role[] T6 = {
    Role.PLAGUE_SPREADER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER, Role.FARMER
  };

  /** Table S: Sam (1), a dead farmer (5), the spreader on 6, a wolf on 4. */
  private static final Role[] SAM_TABLE = {
    Role.SAM, Role.FARMER, Role.FARMER, Role.WOLF, Role.FARMER, Role.PLAGUE_SPREADER
  };

  /** Table C: the carpenter on 1. */
  private static final Role[] CARPENTER_TABLE = {
    Role.CARPENTER, Role.FARMER, Role.WOLF, Role.FARMER, Role.FARMER
  };

  /** A seat list: seat i (1-based) gets roles[i-1], dead if listed in dead. */
  private static Table game(int round, List<PastAction> history, Role[] roles, int... dead) {
    List<Seat> seats = new ArrayList<>();
    for (int i = 0; i < roles.length; i++) {
      int number = i + 1;
      boolean alive = true;
      for (int d : dead) {
        if (d == number) alive = false;
      }
      seats.add(new Seat(number, UUID.randomUUID(), roles[i], alive));
    }
    return new Table(round, seats, history, EnumSet.noneOf(GameSetting.class));
  }

  /** Tonight's PLAGUE (round 2) by the spreader on the target, not blocked. */
  private static PastAction night(int spreader, int target) {
    return new PastAction(2, GamePhase.NIGHT, GameSubPhase.NIGHT, spreader, ActionType.PLAGUE, target, false);
  }

  /** The day plague of the chain (the spreader's PLAGUE in the day), as the engine records it. */
  private static Action day(int spreader, int target) {
    return new Action(spreader, ActionType.PLAGUE, target);
  }

  private static List<Integer> plague(Table table, Action... actions) {
    return DayResolver.plague(table, List.of(actions), null);
  }

  // ---- chain: rule 10 ----

  @Test
  void chainGoesBothWaysAndWraps() {
    // rule 10: the anointed of the night (4) is the only one at dawn; when he speaks the anointing passes to 3 and 5
    Table t = game(2, List.of(night(1, 4)), T6);
    assertEquals(Set.of(4), DayResolver.anointedToday(t));
    assertEquals(List.of(4), plague(t, day(1, 4)));
    assertEquals(List.of(4, 5), plague(t, day(1, 4), day(1, 5)));
    assertEquals(List.of(4, 3), plague(t, day(1, 4), day(1, 3)));
  }

  @Test
  void anointedAfterTwoVictims() {
    // rule 10: after 4 and 5 speak, the nearest alive seats are 3 (left of 4) and 6 (right of 5)
    Table t = game(2, List.of(night(1, 4)), T6);
    assertEquals(List.of(4, 5, 6), plague(t, day(1, 4), day(1, 5), day(1, 6)));
    assertEquals(List.of(4, 5, 3), plague(t, day(1, 4), day(1, 5), day(1, 3)));
    // 2 is not anointed
    assertThrows(InvalidActionException.class, () -> plague(t, day(1, 4), day(1, 5), day(1, 2)));
  }

  @Test
  void chainWrapsFromTheLastSeatToTheFirst() {
    // rule 10: the neighbours of seat 6 are 5 (left) and 1 (right, wrapping around the table)
    Table t = game(2, List.of(night(1, 6)), T6);
    assertThrows(InvalidActionException.class, () -> plague(t, day(1, 6), day(1, 2)));
    assertEquals(List.of(6, 5), plague(t, day(1, 6), day(1, 5)));
  }

  @Test
  void chainReachesTheSpreaderHimself() {
    // rules 10, 47: the spreader is anointed like everybody else and his death passes the anointing on
    Table t = game(2, List.of(night(1, 2)), T6);
    assertEquals(List.of(2, 1), plague(t, day(1, 2), day(1, 1)));
    // with 1 and 2 dead the neighbours of 1 are 6 (left, wrapping) and 3 (right, 2 is dead)
    assertEquals(List.of(2, 1, 6), plague(t, day(1, 2), day(1, 1), day(1, 6)));
    assertEquals(List.of(2, 1, 3), plague(t, day(1, 2), day(1, 1), day(1, 3)));
  }

  @Test
  void deadNeighboursAreSkipped() {
    // rule 10: dead seats are skipped, the anointing goes to the nearest alive seat
    Table t = game(2, List.of(night(1, 4)), T6, 3, 5);
    assertEquals(Set.of(4), DayResolver.anointedToday(t));
    assertEquals(List.of(4, 2), plague(t, day(1, 4), day(1, 2)));
    assertEquals(List.of(4, 6), plague(t, day(1, 4), day(1, 6)));
    // 3 is dead: he cannot be hit
    assertThrows(InvalidActionException.class, () -> plague(t, day(1, 4), day(1, 3)));
  }

  @Test
  void spreaderDeadSinceTheNightStillAnointed() {
    // rule 47: the spreader killed during the night still anointed; his PLAGUE is accepted when dead
    Table t = game(2, List.of(night(1, 4)), T6, 1);
    assertEquals(Set.of(4), DayResolver.anointedToday(t));
    assertEquals(List.of(4), plague(t, day(1, 4)));
  }

  @Test
  void blockedNightPlagueAnointsNobody() {
    // rule 10: a night PLAGUE that was blocked does not anoint anyone
    Table t = game(2, List.of(new PastAction(2, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.PLAGUE, 4, true)), T6);
    assertTrue(DayResolver.anointedToday(t).isEmpty());
    assertThrows(InvalidActionException.class, () -> plague(t, day(1, 4)));
  }

  @Test
  void previousRoundAnointingDoesNotCount() {
    // the anointing of a previous round does not count: at round 3 nobody is anointed
    Table t = game(3, List.of(new PastAction(2, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.PLAGUE, 4, false)), T6);
    assertTrue(DayResolver.anointedToday(t).isEmpty());
  }

  @Test
  void onlyTheSpreaderMaySpread() {
    // only the PLAGUE_SPREADER's seat may send PLAGUE; the action type must be PLAGUE
    Table t = game(2, List.of(night(1, 4)), T6);
    assertThrows(InvalidActionException.class, () -> plague(t, new Action(2, ActionType.PLAGUE, 4)));
    assertThrows(InvalidActionException.class, () -> plague(t, new Action(1, ActionType.REVENGE, 4)));
  }

  @Test
  void anointedCandidateIsNotProtectedBeforeTheStake() {
    // rule 10: an anointed candidate in a ballot can die of plague (no exclusion without the EXTRA)
    Table t = game(2, List.of(night(1, 4)), T6);
    assertEquals(List.of(4), DayResolver.plague(t, List.of(day(1, 4)), null));
  }

  // ---- EXTRA ----

  @Test
  void extraPlagueSkipsTheEliminatedButTheChainGoesOn() {
    // rule 10: the eliminated in EXTRA cannot be hit; the chain goes on with the other anointed
    Table t = game(2, List.of(night(1, 4)), T6);
    assertThrows(InvalidActionException.class, () -> DayResolver.extra(t, 4, List.of(day(1, 4))));
    assertEquals(Set.of(3, 4), DayResolver.extra(t, 3, List.of(day(1, 4))).deaths());
    assertEquals(Set.of(3, 4, 5), DayResolver.extra(t, 3, List.of(day(1, 4), day(1, 5))).deaths());
  }

  @Test
  void samRevengeDeaths() {
    // rule 9: Sam, voted out, kills one other alive seat (4); he dies too and the stake is executed
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    ExtraOutcome out = DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 4)));
    assertEquals(Set.of(1, 4), out.deaths());
    assertTrue(out.executed());
  }

  @Test
  void samRevengeTwiceThrows() {
    // rule 9: revenge once only
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    assertThrows(
        InvalidActionException.class,
        () -> DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 4), new Action(1, ActionType.REVENGE, 2))));
  }

  @Test
  void samRevengeOnHimselfOrADeadSeatThrows() {
    // rule 9: the revenge is on another ALIVE seat: not himself, not the dead 5
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    assertThrows(
        InvalidActionException.class, () -> DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 1))));
    assertThrows(
        InvalidActionException.class, () -> DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 5))));
  }

  @Test
  void samNotVotedCannotRevenge() {
    // rule 9: only Sam, when voted out, takes revenge; a farmer voted out cannot
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    assertThrows(
        InvalidActionException.class, () -> DayResolver.extra(t, 2, List.of(new Action(1, ActionType.REVENGE, 4))));
  }

  @Test
  void samWithoutRevengeOnlyDies() {
    // rule 9: the revenge is optional
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    assertEquals(Set.of(1), DayResolver.extra(t, 1, List.of()).deaths());
  }

  @Test
  void samRevengeAndPlagueTogether() {
    // rules 9, 10: Sam's revenge (4) and the spreader's plague on the anointed 3 both happen in EXTRA
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    assertEquals(
        Set.of(1, 3, 4),
        DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 4), day(6, 3))).deaths());
  }

  @Test
  void samRevengeOnTheAnointed() {
    // rule 9: Sam's revenge can hit an anointed seat too
    Table t = game(2, List.of(night(6, 3)), SAM_TABLE, 5);
    assertEquals(Set.of(1, 3), DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 3))).deaths());
  }

  @Test
  void carpenterSavedFirstTime() {
    // rule 6: the carpenter voted at the stake is saved the first time (LAST_CHANCE recorded, not executed)
    Table t = game(2, List.of(), CARPENTER_TABLE);
    ExtraOutcome out = DayResolver.extra(t, 1, List.of());
    assertTrue(out.deaths().isEmpty());
    assertFalse(out.executed());
    assertEquals(List.of(new Action(1, ActionType.LAST_CHANCE, 1)), out.recorded());
  }

  @Test
  void carpenterDiesSecondTime() {
    // rule 6: he already used his last chance (round 1): the second time he dies
    PastAction used = new PastAction(1, GamePhase.DAY, GameSubPhase.EXTRA, 1, ActionType.LAST_CHANCE, 1, false);
    Table t = game(2, List.of(used), CARPENTER_TABLE);
    ExtraOutcome out = DayResolver.extra(t, 1, List.of());
    assertEquals(Set.of(1), out.deaths());
    assertTrue(out.executed());
    assertTrue(out.recorded().isEmpty());
  }

  @Test
  void carpenterSavedButPlagueStillHitsOthers() {
    // rule 6: the carpenter is saved, but the spreader's plague on the anointed 4 still kills
    Role[] roles = {Role.CARPENTER, Role.FARMER, Role.WOLF, Role.FARMER, Role.FARMER, Role.PLAGUE_SPREADER};
    Table t = game(2, List.of(night(6, 4)), roles);
    ExtraOutcome out = DayResolver.extra(t, 1, List.of(day(6, 4)));
    assertEquals(Set.of(4), out.deaths());
    assertFalse(out.executed());
  }

  @Test
  void otherSeatEliminatedIsExecuted() {
    // rule 6: a seat other than the carpenter dies at the stake; nothing recorded
    Table t = game(2, List.of(), CARPENTER_TABLE);
    ExtraOutcome out = DayResolver.extra(t, 2, List.of());
    assertEquals(Set.of(2), out.deaths());
    assertTrue(out.executed());
    assertTrue(out.recorded().isEmpty());
  }
}
