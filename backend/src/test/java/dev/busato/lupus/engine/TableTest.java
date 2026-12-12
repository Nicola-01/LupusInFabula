package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TableTest {

  private static Seat seat(int number, Role role, boolean alive) {
    return new Seat(number, UUID.randomUUID(), role, alive);
  }

  @Test
  void seatLookupReturnsSeatAndRejectsMissing() {
    Seat wolf = seat(2, Role.WOLF, true);
    Table table = new Table(1, List.of(seat(1, Role.SEER, true), wolf), List.of(), EnumSet.noneOf(GameSetting.class));

    assertEquals(wolf, table.seat(2));
    assertThrows(IllegalArgumentException.class, () -> table.seat(9));
  }

  @Test
  void seatsAreOrderedBySeatAndAliveFiltersDead() {
    Seat a = seat(3, Role.FARMER, true);
    Seat b = seat(1, Role.WOLF, false);
    Seat c = seat(2, Role.SEER, true);
    Table table = new Table(1, List.of(a, b, c), List.of(), EnumSet.noneOf(GameSetting.class));

    assertEquals(List.of(b, c, a), table.seats());
    assertEquals(List.of(c, a), table.alive());
  }

  @Test
  void inPackMatchesPackRoles() {
    Seat wolf = seat(1, Role.WOLF, true);
    Seat seer = seat(2, Role.SEER, true);
    Table table = new Table(1, List.of(wolf, seer), List.of(), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(wolf));
    assertFalse(table.inPack(seer));
  }

  @Test
  void aliveInPackCountsOnlyAlivePackMembers() {
    Table table = new Table(
        2,
        List.of(
            seat(1, Role.WOLF, true),
            seat(2, Role.PUPPY, false),
            seat(3, Role.BERSERKER, true),
            seat(4, Role.FARMER, true)),
        List.of(),
        EnumSet.noneOf(GameSetting.class));

    assertEquals(2, table.aliveInPack());
    assertFalse(table.isFirstNight());
  }

  @Test
  void isFirstNightOnlyInRoundOne() {
    Table table = new Table(1, List.of(), List.of(), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.isFirstNight());
  }

  @Test
  void mutatingInputListDoesNotChangeTable() {
    List<Seat> seats = new ArrayList<>();
    seats.add(seat(1, Role.WOLF, true));
    Table table = new Table(1, seats, new ArrayList<>(), EnumSet.noneOf(GameSetting.class));

    seats.add(seat(2, Role.SEER, true));

    assertEquals(1, table.seats().size());
  }

  @Test
  void emptySettingsAreAllowed() {
    Table table = new Table(1, List.of(), List.of(), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.settings().isEmpty());
  }

  private static PastAction point(int actor, int target, boolean blocked) {
    return new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, ActionType.POINT, target, blocked);
  }

  private static Seat deadAt(int number, Role role, Integer deathRound) {
    return new Seat(number, UUID.randomUUID(), role, false, deathRound);
  }

  @Test
  void dorkyJoinsWhenHePointedAtAWolf() {
    Seat dorky = seat(3, Role.DORKY, true);
    Table table = new Table(2, List.of(seat(1, Role.WOLF, true), seat(2, Role.FARMER, true), dorky),
        List.of(point(3, 1, false)), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(dorky));
  }

  @Test
  void dorkyJoinsEvenIfThePointingWasBlocked() {
    Seat dorky = seat(3, Role.DORKY, true);
    Table table = new Table(2, List.of(seat(1, Role.WOLF, true), seat(2, Role.FARMER, true), dorky),
        List.of(point(3, 1, true)), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(dorky));
  }

  @Test
  void dorkyJoinsWhenHePointedAtThePuppy() {
    Seat dorky = seat(3, Role.DORKY, true);
    Table table = new Table(2, List.of(seat(1, Role.PUPPY, true), seat(2, Role.WOLF, true), dorky),
        List.of(point(3, 1, false)), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(dorky));
  }

  @Test
  void dorkyJoinsWhenNoWolfSideSeatIsAlive() {
    Seat dorky = seat(3, Role.DORKY, true);
    Table table = new Table(2, List.of(deadAt(1, Role.WOLF, 1), seat(2, Role.FARMER, true), dorky),
        List.of(), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(dorky));
  }

  @Test
  void dorkyStaysOutWhenWolvesAreDeadButPuppyIsAlive() {
    Seat dorky = seat(3, Role.DORKY, true);
    Seat puppy = seat(2, Role.PUPPY, true);
    Table table = new Table(2, List.of(deadAt(1, Role.WOLF, 1), puppy, dorky),
        List.of(), EnumSet.noneOf(GameSetting.class));

    assertFalse(table.inPack(dorky));
    // the puppy is alone in the pack, since the dorky stayed out
    assertTrue(table.inPack(puppy));
  }

  // rule 31: the puppy is always in the pack, but with a joined dorky alive he does not attack
  @Test
  void puppyIsInThePackEvenWhenTheDorkyJoined() {
    Seat dorky = seat(2, Role.DORKY, true);
    Seat puppy = seat(3, Role.PUPPY, true);
    Table table = new Table(2, List.of(deadAt(1, Role.WOLF, 1), dorky, puppy),
        List.of(point(2, 1, false)), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(dorky));
    assertTrue(table.inPack(puppy));
    assertFalse(table.puppyMayAttack());
  }

  @Test
  void puppyJoinsWhenTheCorePackIsDead() {
    Seat puppy = seat(2, Role.PUPPY, true);
    Table table = new Table(2, List.of(deadAt(1, Role.WOLF, 1), puppy, seat(3, Role.FARMER, true)),
        List.of(), EnumSet.noneOf(GameSetting.class));

    assertTrue(table.inPack(puppy));
  }

  @Test
  void puppyMayAttackOnlyFromTheSecondRoundAfterTheLastDeath() {
    Seat puppy = seat(2, Role.PUPPY, true);
    List<Seat> alone = List.of(deadAt(1, Role.WOLF, 1), puppy);
    List<PastAction> none = List.of();

    // first night alone (the wolf died in round 1): no attack in round 2, attack from round 3
    assertFalse(new Table(2, alone, none, EnumSet.noneOf(GameSetting.class)).puppyMayAttack());
    assertTrue(new Table(3, alone, none, EnumSet.noneOf(GameSetting.class)).puppyMayAttack());
    // nobody died: round 1 is the first night, no attack
    assertFalse(new Table(1, List.of(puppy), none, EnumSet.noneOf(GameSetting.class)).puppyMayAttack());
  }
}
