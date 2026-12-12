package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActionOptionsTest {

  private static final Set<GameSetting> NO_SETTINGS = EnumSet.noneOf(GameSetting.class);

  private static Seat alive(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, true);
  }

  private static Seat dead(int number, Role role) {
    return new Seat(number, UUID.randomUUID(), role, false);
  }

  private static Table table(int round, List<PastAction> history, Seat... seats) {
    return new Table(round, List.of(seats), history, NO_SETTINGS);
  }

  private static Optional<ActionOption> option(List<ActionOption> options, ActionType type) {
    return options.stream().filter(o -> o.type() == type).findFirst();
  }

  // night

  @Test
  void nightPackOptionHasAllAliveWolvesAsActors() {
    Table t = table(2, List.of(), alive(1, Role.WOLF), alive(2, Role.PUPPY), dead(3, Role.WOLF), alive(4, Role.FARMER));

    ActionOption pack = option(ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()), ActionType.MAUL).orElseThrow();

    // the puppy is outside the pack while a wolf lives, so he is not an actor
    assertEquals(List.of(1), pack.actors());
    // pack members cannot be mauled, and the puppy never can
    assertEquals(List.of(4), pack.targets());
    assertTrue(pack.required());
  }

  @Test
  void seerCannotChooseHimselfNorDeadSeats() {
    Table t = table(2, List.of(), alive(1, Role.SEER), alive(2, Role.FARMER), dead(3, Role.FARMER), alive(4, Role.WOLF));

    ActionOption seer = option(ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()), ActionType.INVESTIGATE).orElseThrow();

    assertEquals(List.of(2, 4), seer.targets());
    assertEquals(List.of(1), seer.actors());
    assertTrue(seer.required());
  }

  @Test
  void knightCannotProtectTheLastEffectiveProtection() {
    List<PastAction> history = List.of(
        new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.PROTECT, 3, false));
    Table t = table(2, history, alive(1, Role.KNIGHT), alive(2, Role.FARMER), alive(3, Role.FARMER), alive(4, Role.WOLF));

    ActionOption knight = option(ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()), ActionType.PROTECT).orElseThrow();

    assertEquals(List.of(1, 2, 4), knight.targets());
  }

  @Test
  void sheriffActionIsOptional() {
    Table t = table(2, List.of(), alive(1, Role.SHERIFF), alive(2, Role.WOLF), alive(3, Role.FARMER));

    ActionOption shot = option(ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()), ActionType.SHOT).orElseThrow();

    assertFalse(shot.required());
  }

  @Test
  void mediumHasNoActionOnTheFirstNight() {
    Table t = new Table(
        1, List.of(alive(1, Role.MEDIUM), alive(2, Role.FARMER), dead(3, Role.FARMER)), List.of(), NO_SETTINGS);

    assertTrue(option(ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()), ActionType.LOOK).isEmpty());
  }

  // day

  @Test
  void voteOptionVotersIncludeDeadSeats() {
    Table t = table(1, List.of(), alive(1, Role.FARMER), dead(2, Role.FARMER), alive(3, Role.FARMER));

    ActionOption vote = option(ActionOptions.of(t, GameSubPhase.VOTE, null, List.of()), ActionType.VOTE).orElseThrow();

    assertEquals(List.of(1, 2, 3), vote.actors());
    assertEquals(List.of(1, 3), vote.targets());
    assertTrue(vote.required());
  }

  @Test
  void ballotVotersExcludeCandidates() {
    Table t = table(1, List.of(), alive(1, Role.FARMER), alive(2, Role.FARMER), alive(3, Role.FARMER), dead(4, Role.FARMER));

    ActionOption ballot = option(ActionOptions.of(t, GameSubPhase.BALLOT_1, null, List.of(2, 3)), ActionType.VOTE).orElseThrow();

    assertEquals(List.of(1), ballot.actors());
    assertEquals(List.of(2, 3), ballot.targets());
  }

  @Test
  void singleBallotCandidateHasNoVoteOption() {
    Table t = table(1, List.of(), alive(1, Role.FARMER), alive(2, Role.FARMER), dead(3, Role.FARMER));

    assertTrue(option(ActionOptions.of(t, GameSubPhase.BALLOT_1, null, List.of(2, 3)), ActionType.VOTE).isEmpty());
  }

  @Test
  void plagueOptionAppearsInVoteWhenSomeoneIsAnointed() {
    List<PastAction> history = List.of(
        new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 3, ActionType.PLAGUE, 1, false));
    Table t = table(1, history, alive(1, Role.FARMER), alive(2, Role.FARMER), alive(3, Role.PLAGUE_SPREADER));

    ActionOption plague = option(ActionOptions.of(t, GameSubPhase.VOTE, null, List.of()), ActionType.PLAGUE).orElseThrow();

    assertEquals(List.of(3), plague.actors());
    assertEquals(List.of(1), plague.targets());
    assertFalse(plague.required());
  }

  @Test
  void revengeOnlyWhenSamWasExecutedInExtra() {
    // the stake has killed Sam: his revenge is offered on the other alive seats
    Table t = table(1, List.of(), dead(1, Role.SAM), alive(2, Role.FARMER), alive(3, Role.WOLF));

    ActionOption revenge = option(ActionOptions.of(t, GameSubPhase.EXTRA, 1, List.of()), ActionType.REVENGE).orElseThrow();
    assertEquals(List.of(1), revenge.actors());
    assertEquals(List.of(2, 3), revenge.targets());
    assertFalse(revenge.required());

    assertTrue(option(ActionOptions.of(t, GameSubPhase.EXTRA, 2, List.of()), ActionType.REVENGE).isEmpty());
    assertTrue(option(ActionOptions.of(t, GameSubPhase.VOTE, null, List.of()), ActionType.REVENGE).isEmpty());
  }

  @Test
  void plagueOptionInExtraNeverOffersTheExecutedSeat() {
    // seat 2 is anointed by the night and was executed at the stake (EXTRA): dead, the anointing does not reach him
    Seat executed = new Seat(2, UUID.randomUUID(), Role.FARMER, false, 1, GameSubPhase.EXTRA);
    Table t = table(1, List.of(new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 4, ActionType.PLAGUE, 2, false)),
        alive(1, Role.FARMER), executed, alive(3, Role.FARMER), alive(4, Role.PLAGUE_SPREADER));

    assertTrue(option(ActionOptions.of(t, GameSubPhase.EXTRA, 2, List.of()), ActionType.PLAGUE).isEmpty());
  }

  @Test
  void plagueOptionInExtraAfterTheChainSkipsTheExecutedNeighbour() {
    // 1 died of plague in VOTE (anointed 2 and 4); 2 is executed at the stake: only 4 is offered
    Seat executed = new Seat(2, UUID.randomUUID(), Role.FARMER, false, 1, GameSubPhase.EXTRA);
    List<PastAction> chain = List.of(
        new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 4, ActionType.PLAGUE, 1, false),
        new PastAction(1, GamePhase.DAY, GameSubPhase.VOTE, 4, ActionType.PLAGUE, 1, false));
    Table chained = table(1, chain, new Seat(1, UUID.randomUUID(), Role.FARMER, false, 1, GameSubPhase.VOTE),
        executed, alive(3, Role.FARMER), alive(4, Role.PLAGUE_SPREADER));

    assertEquals(List.of(4), option(ActionOptions.of(chained, GameSubPhase.EXTRA, 2, List.of()), ActionType.PLAGUE).orElseThrow().targets());
  }

  @Test
  void explorerAndBerserkerOptionsAreOfferedOnlyWhileUnused() {
    Table t = table(2, List.of(), alive(1, Role.EXPLORER), alive(2, Role.BERSERKER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    List<ActionOption> options = ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of());
    ActionOption explore = option(options, ActionType.EXPLORE).orElseThrow();
    ActionOption rage = option(options, ActionType.RAGE).orElseThrow();
    assertEquals(List.of(1), explore.actors());
    assertEquals(List.of(3, 4), explore.targets());
    assertFalse(explore.required());
    assertEquals(List.of(2), rage.actors());
    assertFalse(rage.required());
    // one of the three is sent, so the maul is optional too
    assertFalse(option(options, ActionType.MAUL).orElseThrow().required());

    List<PastAction> used = List.of(
        new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 1, ActionType.EXPLORE, 3, false),
        new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.RAGE, 3, true));
    Table later = table(3, used, alive(1, Role.EXPLORER), alive(2, Role.BERSERKER), alive(3, Role.FARMER), alive(4, Role.FARMER));

    List<ActionOption> laterOptions = ActionOptions.of(later, GameSubPhase.NIGHT, null, List.of());
    assertTrue(option(laterOptions, ActionType.EXPLORE).isEmpty());
    assertTrue(option(laterOptions, ActionType.RAGE).isEmpty());
    assertTrue(option(laterOptions, ActionType.MAUL).orElseThrow().required());
  }

  @Test
  void dorkyOutsideThePackHasARequiredPointOption() {
    Table t = table(2, List.of(), alive(1, Role.WOLF), alive(2, Role.DORKY), alive(3, Role.FARMER));

    ActionOption point = option(ActionOptions.of(t, GameSubPhase.NIGHT, null, List.of()), ActionType.POINT).orElseThrow();

    assertEquals(List.of(2), point.actors());
    assertEquals(List.of(1, 3), point.targets());
    assertTrue(point.required());
  }
}
