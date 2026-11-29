package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.model.GameSetting;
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
}
