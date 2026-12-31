package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Victory rules of rules.md 12-19, 34, checked through VictoryChecker with explicit tables. */
class VictoryRulesTest {

  /** One entry of a table: a role and whether the seat is alive. */
  private record S(Role role, boolean alive) {}

  private static S a(Role role) {
    return new S(role, true);
  }

  private static S d(Role role) {
    return new S(role, false);
  }

  /** Seats numbered from 1, round 2, all the given history (empty if none). */
  private static Table table(List<S> entries, PastAction... history) {
    List<Seat> seats = new ArrayList<>();
    for (int i = 0; i < entries.size(); i++) {
      S e = entries.get(i);
      seats.add(new Seat(i + 1, UUID.randomUUID(), e.role(), e.alive()));
    }
    return new Table(2, seats, List.of(history), EnumSet.noneOf(GameSetting.class));
  }

  /** A POINT by actor on target, in round 1 (night). */
  private static PastAction point(int actor, int target) {
    return new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, ActionType.POINT, target, false);
  }

  private static Optional<WinFaction> check(Table t) {
    return VictoryChecker.check(t, null);
  }

  // rule 14: equal sides, a killer alive outside the pack -> the game goes on
  @Test
  void equalWithEachKillerAliveGoesOn() {
    for (Role killer : List.of(Role.SHERIFF, Role.KAMIKAZE, Role.SAM, Role.PLAGUE_SPREADER)) {
      Table t = table(List.of(a(Role.WOLF), a(killer)));
      assertEquals(Optional.empty(), check(t), "killer " + killer);
    }
  }

  // rule 14: equal sides, no killer alive -> the wolves win
  @Test
  void equalWithoutKillersWolvesWin() {
    for (Role other : List.of(Role.FARMER, Role.KNIGHT, Role.SEER, Role.MEDIUM, Role.MASON,
        Role.HOBBIT, Role.CARPENTER, Role.HAMSTER, Role.JESTER)) {
      Table t = table(List.of(a(Role.WOLF), a(other)));
      assertEquals(Optional.of(WinFaction.WOLVES), check(t), "other " + other);
    }
  }

  // rule 14: a dead killer no longer counts
  @Test
  void deadKillerDoesNotCount() {
    Table t = table(List.of(a(Role.WOLF), a(Role.FARMER), d(Role.SHERIFF)));

    assertEquals(Optional.of(WinFaction.WOLVES), check(t));
  }

  // rule 14: giuda counts against the wolves, like any other seat outside the pack
  @Test
  void giudaCountsAsOther() {
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.GIUDA)))));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.GIUDA), a(Role.FARMER)))));
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.WOLF), a(Role.GIUDA), a(Role.FARMER)))));
  }

  // rule 14, 16: illusionist counts against the wolves, like any other seat outside the pack
  @Test
  void illusionistCountsAsOther() {
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.ILLUSIONIST)))));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.ILLUSIONIST), a(Role.FARMER)))));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.ILLUSIONIST), a(Role.SHERIFF)))));
  }

  // rule 14, 19: a dorky who has not joined counts against the wolves
  @Test
  void dorkyOutsideCountsAsOther() {
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.DORKY)))));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.DORKY), a(Role.FARMER)))));
  }

  // rule 12, 19: a dorky who pointed at a wolf-side seat joined the pack (seat 2 points at seat 1)
  @Test
  void joinedDorkyCountsForThePack() {
    PastAction join = point(2, 1);

    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.DORKY), a(Role.FARMER)), join)));
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.DORKY), a(Role.FARMER), a(Role.FARMER)), join)));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.DORKY), a(Role.FARMER), a(Role.SHERIFF)), join)));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.DORKY), a(Role.FARMER), a(Role.FARMER), a(Role.FARMER)),
            join)));
  }

  // rule 34: an alive puppy always counts for the wolves
  @Test
  void puppyCountsForTheWolves() {
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.PUPPY), a(Role.FARMER), a(Role.FARMER)))));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.PUPPY), a(Role.FARMER), a(Role.SHERIFF)))));
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.PUPPY), a(Role.FARMER)))));
  }

  // rule 34: a puppy alone (the wolves are dead) is the pack, and counts as one wolf
  @Test
  void lonePuppy() {
    assertEquals(Optional.empty(),
        check(table(List.of(d(Role.WOLF), a(Role.PUPPY), a(Role.FARMER), a(Role.SHERIFF)))));
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(d(Role.WOLF), a(Role.PUPPY), a(Role.FARMER)))));
  }

  // rule 19: a dorky alone (no wolf-side seat alive) joins, so the game goes on
  @Test
  void dorkyAloneJoinsSoTheGameGoesOn() {
    Table t = table(List.of(d(Role.WOLF), a(Role.DORKY), a(Role.FARMER), a(Role.FARMER), a(Role.SHERIFF)));

    assertEquals(Optional.empty(), check(t));
  }

  // rule 15: giuda or illusionist alone are no wolves: the farmers win
  @Test
  void giudaOrIllusionistAloneAreNoWolves() {
    assertEquals(Optional.of(WinFaction.FARMERS),
        check(table(List.of(d(Role.WOLF), a(Role.GIUDA), a(Role.FARMER)))));
    assertEquals(Optional.of(WinFaction.FARMERS),
        check(table(List.of(d(Role.WOLF), a(Role.ILLUSIONIST), a(Role.FARMER)))));
  }

  // rule 15: the hamster alive at the last wolf's death wins with the farmers' side
  @Test
  void hamsterAliveAtTheLastWolf() {
    assertEquals(Optional.of(WinFaction.HAMSTER),
        check(table(List.of(d(Role.WOLF), a(Role.HAMSTER), a(Role.FARMER)))));
    assertEquals(Optional.of(WinFaction.FARMERS),
        check(table(List.of(d(Role.WOLF), d(Role.HAMSTER), a(Role.FARMER)))));
  }

  // rule 12, 51: the jester burnt at the stake wins even against a bigger pack
  @Test
  void jesterExecutedWinsEvenAgainstABiggerPack() {
    Table t = table(List.of(d(Role.JESTER), a(Role.WOLF), a(Role.WOLF), a(Role.FARMER)));

    assertEquals(Optional.of(WinFaction.JESTER), VictoryChecker.check(t, 1));
  }

  // rule 51: the jester burnt at the stake wins even with no wolves left
  @Test
  void jesterExecutedWinsEvenWithNoWolvesLeft() {
    Table t = table(List.of(d(Role.JESTER), d(Role.WOLF), a(Role.FARMER), a(Role.FARMER)));

    assertEquals(Optional.of(WinFaction.JESTER), VictoryChecker.check(t, 1));
  }

  // rule 12: a dead jester who was not burnt at the stake does not win
  @Test
  void jesterDeadNotExecutedDoesNotWin() {
    Table t = table(List.of(d(Role.JESTER), a(Role.WOLF), a(Role.FARMER), a(Role.FARMER), a(Role.SHERIFF)));

    assertEquals(Optional.empty(), VictoryChecker.check(t, null));

    // seat 3 is a dead farmer, burnt today: no jester win
    Table burnt = table(List.of(d(Role.JESTER), a(Role.WOLF), d(Role.FARMER), a(Role.FARMER), a(Role.SHERIFF)));
    assertEquals(Optional.empty(), VictoryChecker.check(burnt, 3));
  }

  // rule 14: an alive jester counts as an other
  @Test
  void jesterAliveCountsAsOther() {
    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.WOLF), a(Role.JESTER), a(Role.FARMER)))));
    assertEquals(Optional.empty(),
        check(table(List.of(a(Role.WOLF), a(Role.WOLF), a(Role.JESTER), a(Role.SHERIFF)))));
  }

  // rule 14, 16: mixed roles outside the pack all count against the wolves
  @Test
  void mixedOutsidersCountAsOthers() {
    List<S> base = List.of(a(Role.WOLF), a(Role.BERSERKER), a(Role.GIUDA), a(Role.ILLUSIONIST),
        a(Role.DORKY), a(Role.FARMER), a(Role.FARMER));

    assertEquals(Optional.empty(), check(table(base)));

    assertEquals(Optional.of(WinFaction.WOLVES),
        check(table(List.of(a(Role.WOLF), a(Role.BERSERKER), a(Role.GIUDA), a(Role.ILLUSIONIST)))));
  }

  // rule 15: the wolves and berserkers dead, only giuda and illusionist left outside: the farmers win
  @Test
  void allWolvesDeadOnlyOutsidersLeft() {
    Table t = table(List.of(d(Role.WOLF), d(Role.BERSERKER), a(Role.GIUDA), a(Role.ILLUSIONIST), a(Role.FARMER)));

    assertEquals(Optional.of(WinFaction.FARMERS), check(t));
  }
}
