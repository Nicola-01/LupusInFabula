package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VictoryCheckerTest {

  private static Table table(Role... roles) {
    List<Seat> seats = new ArrayList<>();
    for (int i = 0; i < roles.length; i++) {
      seats.add(new Seat(i + 1, UUID.randomUUID(), roles[i], true));
    }
    return new Table(1, seats, List.of(), EnumSet.noneOf(GameSetting.class));
  }

  @Test
  void jesterBurntWinsAlone() {
    Table t = table(Role.JESTER, Role.WOLF, Role.FARMER);

    assertEquals(Optional.of(WinFaction.JESTER), VictoryChecker.check(t, 1));
  }

  @Test
  void noWolvesMeansFarmers() {
    Table t = table(Role.FARMER, Role.SEER, Role.SHERIFF);

    assertEquals(Optional.of(WinFaction.FARMERS), VictoryChecker.check(t, null));
  }

  @Test
  void noWolvesWithHamsterAliveMeansHamster() {
    Table t = table(Role.FARMER, Role.HAMSTER, Role.SEER);

    assertEquals(Optional.of(WinFaction.HAMSTER), VictoryChecker.check(t, null));
  }

  @Test
  void morePackThanOthersMeansWolves() {
    Table t = table(Role.WOLF, Role.WOLF, Role.BERSERKER, Role.FARMER, Role.FARMER);

    assertEquals(Optional.of(WinFaction.WOLVES), VictoryChecker.check(t, null));
  }

  @Test
  void equalWithSheriffAliveIsNotAVictory() {
    Table t = table(Role.WOLF, Role.WOLF, Role.SHERIFF, Role.FARMER);

    assertEquals(Optional.empty(), VictoryChecker.check(t, null));
  }

  @Test
  void equalWithoutKillersMeansWolves() {
    Table t = table(Role.WOLF, Role.WOLF, Role.FARMER, Role.SEER);

    assertEquals(Optional.of(WinFaction.WOLVES), VictoryChecker.check(t, null));
  }

  @Test
  void dorkyCountsForNoSide() {
    Table t = table(Role.WOLF, Role.WOLF, Role.DORKY, Role.FARMER, Role.FARMER, Role.FARMER);

    assertEquals(Optional.empty(), VictoryChecker.check(t, null));
  }

  @Test
  void dorkyExcludedMakesEqualCountWolves() {
    // with the dorky counted this would be 2 vs 3 (no victory)
    Table t = table(Role.WOLF, Role.WOLF, Role.DORKY, Role.FARMER, Role.FARMER);

    assertEquals(Optional.of(WinFaction.WOLVES), VictoryChecker.check(t, null));
  }

  @Test
  void giudaExcludedMakesEqualCountWolves() {
    // with giuda counted this would be 2 vs 3 (no victory)
    Table t = table(Role.WOLF, Role.WOLF, Role.GIUDA, Role.FARMER, Role.FARMER);

    assertEquals(Optional.of(WinFaction.WOLVES), VictoryChecker.check(t, null));
  }

  @Test
  void puppyOutsidePackCountsForTheWolves() {
    // the wolf lives, so the puppy is outside the pack, but he knows he is a wolf: 2 against 2
    Table t = table(Role.WOLF, Role.PUPPY, Role.FARMER, Role.FARMER);

    assertEquals(Optional.of(WinFaction.WOLVES), VictoryChecker.check(t, null));
  }
}
