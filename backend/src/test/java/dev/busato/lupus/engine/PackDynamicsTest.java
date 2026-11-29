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
import dev.busato.lupus.model.WinFaction;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Who is in the wolf pack over time: the puppy, the dorky, and what they change for the seer and the medium. */
class PackDynamicsTest {

  private static final Set<GameSetting> NO_SETTINGS = EnumSet.noneOf(GameSetting.class);

  private static Seat alive(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, true);
  }

  private static Seat dead(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, false);
  }

  private static Seat deadAt(int number, Role role, int round) {
    return new Seat(number, UUID.randomUUID(), role, false, round);
  }

  /** A table on the given round with the given history. */
  private static Table at(int round, List<PastAction> history, Seat... seats) {
    return new Table(round, List.of(seats), history, NO_SETTINGS);
  }

  /** A table on round 2 (not the first night) with no history. */
  private static Table table(Seat... seats) {
    return at(2, List.of(), seats);
  }

  private static Action act(int actor, ActionType type, Integer target) {
    return new Action(actor, type, target);
  }

  private static PastAction past(int round, int actor, ActionType type, Integer target) {
    return new PastAction(round, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, type, target, false);
  }

  // puppy

  // rule 18: the puppy may attack only from the second round after the last other pack member died
  @Test
  void puppyMayAttackTimeline() {
    Seat wolf = deadAt(1, Role.WOLF, 2);
    assertFalse(at(3, List.of(), wolf, alive(2, Role.PUPPY), alive(3, Role.FARMER), alive(4, Role.FARMER))
        .puppyMayAttack());
    assertTrue(at(4, List.of(), wolf, alive(2, Role.PUPPY), alive(3, Role.FARMER), alive(4, Role.FARMER))
        .puppyMayAttack());
  }

  // rule 18: the last pack member to die decides the delay, not the first one
  @Test
  void puppyMayAttackUsesTheLastPackDeath() {
    Seat wolf1 = deadAt(1, Role.WOLF, 2);
    Seat wolf2 = deadAt(2, Role.WOLF, 3);
    assertFalse(at(4, List.of(), wolf1, wolf2, alive(3, Role.PUPPY), alive(4, Role.FARMER), alive(5, Role.FARMER))
        .puppyMayAttack());
    assertTrue(at(5, List.of(), wolf1, wolf2, alive(3, Role.PUPPY), alive(4, Role.FARMER), alive(5, Role.FARMER))
        .puppyMayAttack());
  }

  // rule 46: a puppy with no other wolf from the start does not attack on round 1, does on round 2
  @Test
  void puppyAloneFromTheStart() {
    Table first = at(1, List.of(), alive(1, Role.PUPPY), alive(2, Role.FARMER), alive(3, Role.FARMER), alive(4, Role.FARMER));
    assertFalse(first.puppyMayAttack());

    Table second = table(alive(1, Role.PUPPY), alive(2, Role.FARMER), alive(3, Role.FARMER), alive(4, Role.FARMER));
    assertTrue(second.puppyMayAttack());
    NightResult r = NightResolver.resolve(second, List.of(act(1, ActionType.MAUL, 2)));
    assertEquals(Set.of(2), r.deaths());
  }

  // a puppy is not in the pack while a wolf lives: he cannot maul, the wolf does
  @Test
  void puppyWithAWolfAliveCannotMaul() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.PUPPY), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3))));
    assertEquals(Set.of(3), NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))).deaths());
  }

  // a puppy who may attack must attack: an empty night is refused
  @Test
  void puppyThatMayAttackMustAttack() {
    Table t = at(3, List.of(), deadAt(1, Role.WOLF, 1), alive(2, Role.PUPPY), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of()));
  }

  // while a wolf lives, the MAUL option is for the wolf alone, not for the puppy
  @Test
  void maulOptionExcludesThePuppyWhileAWolfLives() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.PUPPY), alive(3, Role.FARMER), alive(4, Role.FARMER));

    ActionOption maul = ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()).stream()
        .filter(o -> o.type() == ActionType.MAUL)
        .findFirst()
        .orElseThrow();
    assertEquals(List.of(1), maul.actors());
  }

  // rule 31: if the dorky joined the pack, the puppy does not attack; the dorky mauls instead
  @Test
  void puppyDoesNotAttackWhenTheDorkyJoined() {
    Table t =
        at(
            3,
            List.of(past(1, 2, ActionType.POINT, 3)),
            deadAt(1, Role.WOLF, 1),
            alive(2, Role.DORKY),
            alive(3, Role.PUPPY),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(3, ActionType.MAUL, 4))));
    assertEquals(Set.of(4), NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 4))).deaths());
  }

  // the puppy rejoins the pack once the dorky (the last other pack member) is dead, and waits two rounds
  @Test
  void puppyRejoinsAfterTheDorkyDies() {
    List<PastAction> history = List.of(past(1, 2, ActionType.POINT, 1));
    Seat wolf = deadAt(1, Role.WOLF, 1);
    Seat dorky = deadAt(2, Role.DORKY, 3);

    Table round4 = at(4, history, wolf, dorky, alive(3, Role.PUPPY), alive(4, Role.FARMER), alive(5, Role.FARMER));
    assertFalse(round4.puppyMayAttack());
    assertTrue(NightResolver.resolve(round4, List.of()).deaths().isEmpty());

    Table round5 = at(5, history, wolf, dorky, alive(3, Role.PUPPY), alive(4, Role.FARMER), alive(5, Role.FARMER));
    assertEquals(Set.of(4), NightResolver.resolve(round5, List.of(act(3, ActionType.MAUL, 4))).deaths());
  }

  // dorky

  // rule 12, 19: pointing at a farmer keeps the dorky out, so he must keep pointing
  @Test
  void dorkyPointingAtAFarmerStaysOut() {
    List<PastAction> history = List.of(past(1, 2, ActionType.POINT, 3));
    Table t =
        at(
            2,
            history,
            alive(1, Role.WOLF),
            alive(2, Role.DORKY),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    assertFalse(t.inPack(t.seat(2)));
    assertEquals(
        Set.of(5), NightResolver.resolve(t, List.of(act(2, ActionType.POINT, 4), act(1, ActionType.MAUL, 5))).deaths());
    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 5))));
  }

  // pointing at Giuda (not a wolf side seat) keeps the dorky out
  @Test
  void dorkyPointingAtGiudaStaysOut() {
    Table t =
        at(
            2,
            List.of(past(1, 2, ActionType.POINT, 3)),
            alive(1, Role.WOLF),
            alive(2, Role.DORKY),
            alive(3, Role.GIUDA),
            alive(4, Role.FARMER));

    assertFalse(t.inPack(t.seat(2)));
  }

  // rule 19: the pointing stays in the history after the wolf died, so the dorky stays in the pack
  @Test
  void dorkyWhoPointedAtAWolfThatDiedStaysIn() {
    Table t =
        at(
            2,
            List.of(past(1, 3, ActionType.POINT, 1)),
            deadAt(1, Role.WOLF, 1),
            alive(2, Role.WOLF),
            alive(3, Role.DORKY),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    assertTrue(t.inPack(t.seat(3)));
    assertEquals(Set.of(4), NightResolver.resolve(t, List.of(act(3, ActionType.MAUL, 4))).deaths());
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 4), act(3, ActionType.MAUL, 5))));
  }

  // rule 12: if no wolf-side seat is alive, the dorky becomes the pack and joins without pointing
  @Test
  void dorkyJoinsWhenTheWholeWolfSideIsDead() {
    Table t = table(dead(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertTrue(t.inPack(t.seat(2)));
    assertEquals(Set.of(3), NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3))).deaths());
  }

  // rule 12: pointing at the berserker or the explorer makes the dorky join too
  @ParameterizedTest
  @EnumSource(value = Role.class, names = {"BERSERKER", "EXPLORER"})
  void dorkyPointingAtBerserkerOrExplorerJoins(Role wolfSide) {
    Table t =
        at(
            2,
            List.of(past(1, 2, ActionType.POINT, 1)),
            alive(1, wolfSide),
            alive(2, Role.DORKY),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER));

    assertTrue(t.inPack(t.seat(2)));
  }

  // rule 45: the pointing made tonight counts at once, already for this morning's victory check
  @Test
  void dorkyPointingTonightCountsForThisMorningsVictory() {
    Table night =
        at(
            1,
            List.of(),
            alive(1, Role.WOLF),
            alive(2, Role.DORKY),
            alive(3, Role.FARMER),
            alive(4, Role.SHERIFF));

    assertEquals(
        Set.of(3),
        NightResolver.resolve(night, List.of(act(2, ActionType.POINT, 1), act(1, ActionType.MAUL, 3))).deaths());

    Table morning =
        at(
            1,
            List.of(
                new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.POINT, 1, false),
                new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.MAUL, 3, false)),
            alive(1, Role.WOLF),
            alive(2, Role.DORKY),
            deadAt(3, Role.FARMER, 1),
            alive(4, Role.SHERIFF));

    assertEquals(Optional.of(WinFaction.WOLVES), VictoryChecker.check(morning, null));
  }

  // seer and medium

  // rule 44 / 4.9: Giuda looks like a farmer and the illusionist like nothing to the seer
  @Test
  void seerSeesGiudaAndIllusionistAsNotWolves() {
    Table t =
        table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.GIUDA), alive(4, Role.ILLUSIONIST), alive(5, Role.FARMER));

    NightResult a =
        NightResolver.resolve(
            t, List.of(act(2, ActionType.INVESTIGATE, 3), act(4, ActionType.BLOCK, 5), act(1, ActionType.MAUL, 5)));
    assertEquals(List.of(new Insight(2, 3, false)), a.insights());

    NightResult b =
        NightResolver.resolve(
            t, List.of(act(2, ActionType.INVESTIGATE, 4), act(4, ActionType.BLOCK, 5), act(1, ActionType.MAUL, 5)));
    assertEquals(List.of(new Insight(2, 4, false)), b.insights());
  }

  // the berserker and the explorer are wolves for the seer, even before they attack
  @Test
  void seerSeesBerserkerAndExplorerAsWolves() {
    Table t =
        table(alive(1, Role.BERSERKER), alive(2, Role.EXPLORER), alive(3, Role.SEER), alive(4, Role.FARMER), alive(5, Role.FARMER));

    assertEquals(
        List.of(new Insight(3, 1, true)),
        NightResolver.resolve(t, List.of(act(3, ActionType.INVESTIGATE, 1), act(1, ActionType.MAUL, 4))).insights());
    assertEquals(
        List.of(new Insight(3, 2, true)),
        NightResolver.resolve(t, List.of(act(3, ActionType.INVESTIGATE, 2), act(1, ActionType.MAUL, 4))).insights());
  }

  // rule 44: the medium always sees a dead puppy as a wolf
  @Disabled("BUG: dead puppy outside the pack, medium LOOK; expected wolf=true, actual wolf=false")
  @Test
  void mediumSeesADeadPuppyAsAWolf() {
    Table t =
        at(
            3,
            List.of(),
            alive(1, Role.WOLF),
            dead(2, Role.PUPPY),
            alive(3, Role.MEDIUM),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.LOOK, 2), act(1, ActionType.MAUL, 4)));
    assertEquals(List.of(new Insight(3, 2, true)), r.insights());
  }

  // rule 44: the medium always sees a dead dorky as a wolf, even if he never joined the pack
  @Disabled("BUG: dead dorky who never joined, medium LOOK; expected wolf=true, actual wolf=false")
  @Test
  void mediumSeesADeadDorkyWhoNeverJoinedAsAWolf() {
    Table t =
        at(
            3,
            List.of(),
            alive(1, Role.WOLF),
            dead(2, Role.DORKY),
            alive(3, Role.MEDIUM),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(3, ActionType.LOOK, 2), act(1, ActionType.MAUL, 4)));
    assertEquals(List.of(new Insight(3, 2, true)), r.insights());
  }

  // rule 44: a dead wolf is a wolf; a dead farmer, giuda or hamster is not
  @Test
  void mediumOnDeadWolfFarmerGiudaHamster() {
    Table t =
        at(
            3,
            List.of(),
            alive(1, Role.WOLF),
            alive(2, Role.MEDIUM),
            alive(3, Role.FARMER),
            dead(4, Role.WOLF),
            dead(5, Role.FARMER),
            dead(6, Role.GIUDA),
            dead(7, Role.HAMSTER));

    assertEquals(
        List.of(new Insight(2, 4, true)),
        NightResolver.resolve(t, List.of(act(2, ActionType.LOOK, 4), act(1, ActionType.MAUL, 3))).insights());
    assertEquals(
        List.of(new Insight(2, 5, false)),
        NightResolver.resolve(t, List.of(act(2, ActionType.LOOK, 5), act(1, ActionType.MAUL, 3))).insights());
    assertEquals(
        List.of(new Insight(2, 6, false)),
        NightResolver.resolve(t, List.of(act(2, ActionType.LOOK, 6), act(1, ActionType.MAUL, 3))).insights());
    assertEquals(
        List.of(new Insight(2, 7, false)),
        NightResolver.resolve(t, List.of(act(2, ActionType.LOOK, 7), act(1, ActionType.MAUL, 3))).insights());
  }

  // rule 49: somebody is dead on round 2, so the medium must look
  @Test
  void mediumMustLookWhenSomeoneIsDead() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.MEDIUM), alive(3, Role.FARMER), dead(4, Role.FARMER));

    assertThrows(InvalidActionException.class, () -> NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))));
  }

  // rule 49: nobody dead, so the medium has no action at all
  @Test
  void mediumWithoutDeadHasNoAction() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.MEDIUM), alive(3, Role.FARMER), alive(4, Role.FARMER));

    assertEquals(Set.of(3), NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 3))).deaths());
    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.LOOK, 3), act(1, ActionType.MAUL, 3))));
  }

  // the medium may look only at seats dead before the night started
  @Test
  void mediumCannotLookAtSomeoneDeadOnlyFromTonight() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.MEDIUM), alive(3, Role.FARMER), dead(4, Role.FARMER));

    assertThrows(
        InvalidActionException.class,
        () -> NightResolver.resolve(t, List.of(act(2, ActionType.LOOK, 3), act(1, ActionType.MAUL, 3))));
  }

  // sheriff

  // rules 20, 22: a shot at an evil or victory-stealing seat kills that seat
  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"BERSERKER", "EXPLORER", "DORKY", "PUPPY", "GIUDA", "HAMSTER", "JESTER"})
  void sheriffKillsEvilAndVictoryStealers(Role target) {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.SHERIFF),
            alive(3, target),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));
    List<Action> night = new ArrayList<>(List.of(act(2, ActionType.SHOT, 3), act(1, ActionType.MAUL, 4)));
    if (target == Role.DORKY) {
      night.add(act(3, ActionType.POINT, 5));
    }

    assertEquals(Set.of(3, 4), NightResolver.resolve(t, night).deaths());
  }

  // rules 20, 22: a shot at a good or neutral seat kills the sheriff instead
  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {
        "FARMER", "KNIGHT", "SEER", "MASON", "HOBBIT", "KAMIKAZE", "SAM", "CARPENTER", "MEDIUM", "ILLUSIONIST",
        "PLAGUE_SPREADER"
      })
  void sheriffDiesOnGoodAndNeutral(Role target) {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.SHERIFF),
            alive(3, target),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));
    List<Action> night = new ArrayList<>(List.of(act(2, ActionType.SHOT, 3), act(1, ActionType.MAUL, 4)));
    switch (target) {
      case KNIGHT -> night.add(act(3, ActionType.PROTECT, 5));
      case SEER -> night.add(act(3, ActionType.INVESTIGATE, 5));
      case ILLUSIONIST -> night.add(act(3, ActionType.BLOCK, 5));
      case PLAGUE_SPREADER -> night.add(act(3, ActionType.PLAGUE, 5));
      default -> { }
    }

    assertEquals(Set.of(2, 4), NightResolver.resolve(t, night).deaths());
  }
}
