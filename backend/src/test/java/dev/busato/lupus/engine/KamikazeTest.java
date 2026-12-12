package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class KamikazeTest {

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

  // rule 3: the wolf who mauled the kamikaze dies with him; the other wolf did not visit

  @Test
  void onlyTheAttackingWolfExplodes() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.WOLF), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.MAUL, 3)));

    assertEquals(Set.of(2, 3), r.deaths());
  }

  // rule 3: the seer visited the kamikaze, so he dies in the explosion

  @Test
  void seerWhoInvestigatedTheKamikazeDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  // rule 3: the plague spreader who anointed the kamikaze visited him, so he dies in the explosion

  @Test
  void plagueSpreaderWhoAnointedTheKamikazeDies() {
    Table t =
        table(alive(1, Role.WOLF), alive(2, Role.PLAGUE_SPREADER), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.PLAGUE, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  // rule 29: the sheriff who shot the kamikaze (a good role) dies, then he is a visitor and dies in the explosion

  @Test
  void sheriffWhoShotTheMauledKamikazeDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SHERIFF), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.SHOT, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  // rule 3: the blocked seer still visited the seer's target, not the kamikaze; the illusionist visited the seer

  @Test
  void blockedVisitorStillDies() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.SEER),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.ILLUSIONIST),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(4, ActionType.BLOCK, 2), act(2, ActionType.INVESTIGATE, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  // rule 3: a blocked attacker still visits, but the kamikaze is not dead, so nobody explodes

  @Test
  void blockedAttackerMeansNoDeathAndNoExplosion() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.FARMER),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.ILLUSIONIST),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(4, ActionType.BLOCK, 1), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(), r.deaths());
  }

  // rule 43: blocking a wolf who is not the attacker has no effect on the kamikaze

  @Test
  void blockingANonAttackingWolfDoesNotSaveTheKamikaze() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.WOLF),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.ILLUSIONIST),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(4, ActionType.BLOCK, 1), act(2, ActionType.MAUL, 3)));

    assertEquals(Set.of(2, 3), r.deaths());
  }

  // rule 41: the knight cannot save the kamikaze from rage; the berserker dies, takes the knight with him

  @Test
  void protectedKamikazeRagedDiesAndTakesTheKnight() {
    Table t =
        table(
            alive(1, Role.BERSERKER),
            alive(2, Role.KNIGHT),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.PROTECT, 3), act(1, ActionType.RAGE, 3), act(1, ActionType.RAGE, 4)));

    assertEquals(Set.of(1, 2, 3, 4), r.deaths());
  }

  // rule 41: the explorer's explosion kills the visitors even if the kamikaze was protected

  @Test
  void protectedVisitorDiesInTheExplosion() {
    Table t =
        table(
            alive(1, Role.EXPLORER),
            alive(2, Role.KNIGHT),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.SEER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.PROTECT, 4), act(4, ActionType.INVESTIGATE, 3), act(1, ActionType.EXPLORE, 3)));

    assertEquals(Set.of(1, 3, 4), r.deaths());
  }

  // rule 41: a protected visitor dies when the kamikaze is mauled, even if the kamikaze is not protected

  @Test
  void protectedVisitorDiesWhenTheKamikazeIsMauled() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.SEER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.PROTECT, 4), act(4, ActionType.INVESTIGATE, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 3, 4), r.deaths());
  }

  // rule 41: a kamikaze protected against a maul survives, so the visitors live

  @Test
  void protectedAndMauledKamikazeLetsTheVisitorsLive() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.SEER),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.PROTECT, 3), act(4, ActionType.INVESTIGATE, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(), r.deaths());
  }

  // rule 3: the dorky who pointed at the kamikaze visited him (POINT has a target), so he dies in the explosion

  @Test
  void dorkyWhoPointedAtTheKamikazeDies() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(2, ActionType.POINT, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 2, 3), r.deaths());
  }

  // rule 3: the illusionist who blocked the kamikaze visited him, so he dies even if the knight protected him

  @Test
  void illusionistWhoBlockedTheKamikazeDiesEvenIfProtected() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.KNIGHT),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.ILLUSIONIST),
            alive(5, Role.FARMER));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.PROTECT, 4), act(4, ActionType.BLOCK, 3), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 3, 4), r.deaths());
  }

  // rule 15: the explosion kills the last wolf, so the farmers win

  @Test
  void explosionKillingTheLastWolfMakesTheFarmersWin() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.KAMIKAZE),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));

    NightResult r = NightResolver.resolve(t, List.of(act(1, ActionType.MAUL, 2)));

    assertEquals(Set.of(1, 2), r.deaths());

    Table morning =
        table(
            dead(1, Role.WOLF),
            dead(2, Role.KAMIKAZE),
            alive(3, Role.FARMER),
            alive(4, Role.FARMER),
            alive(5, Role.FARMER));
    assertEquals(Optional.of(WinFaction.FARMERS), VictoryChecker.check(morning, null));
  }

  // rule 3: visitors of another seat do not die: only the visitors of the dead kamikaze

  @Test
  void visitorsOfAnotherSeatDoNotDie() {
    Table t = table(alive(1, Role.WOLF), alive(2, Role.SEER), alive(3, Role.KAMIKAZE), alive(4, Role.FARMER));

    NightResult r =
        NightResolver.resolve(t, List.of(act(2, ActionType.INVESTIGATE, 4), act(1, ActionType.MAUL, 3)));

    assertEquals(Set.of(1, 3), r.deaths());
  }

  // rule 29: a shot on a good role kills the sheriff, the kamikaze lives and nobody explodes

  @Test
  void kamikazeNotDeadNoExplosionEvenWithVisitors() {
    Table t =
        table(
            alive(1, Role.WOLF),
            alive(2, Role.SEER),
            alive(3, Role.KAMIKAZE),
            alive(4, Role.FARMER),
            alive(5, Role.SHERIFF));

    NightResult r =
        NightResolver.resolve(
            t,
            List.of(
                act(2, ActionType.INVESTIGATE, 3), act(5, ActionType.SHOT, 3), act(1, ActionType.MAUL, 4)));

    assertEquals(Set.of(4, 5), r.deaths());
  }
}
