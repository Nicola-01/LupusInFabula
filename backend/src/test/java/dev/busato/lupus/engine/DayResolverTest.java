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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DayResolverTest {

  private static final Random RANDOM = new Random(42);

  private static Seat seat(int number, Role role, boolean alive) {
    return new Seat(number, UUID.randomUUID(), role, alive);
  }

  private static Table table(int round, List<Seat> seats, List<PastAction> history) {
    return new Table(round, seats, history, EnumSet.noneOf(GameSetting.class));
  }

  /** Five farmers, seats 1..5, all alive. */
  private static Table fiveFarmers() {
    List<Seat> seats = new ArrayList<>();
    for (int i = 1; i <= 5; i++) seats.add(seat(i, Role.FARMER, true));
    return table(1, seats, List.of());
  }

  @Test
  void clearFirstVoteStillGoesToBallotBetweenTopAndSecond() {
    // rules 6.2: the second always has a vote (the top seat votes for another alive seat), so no direct result
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2), new Vote(5, 2));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM);

    assertNull(outcome.eliminated());
    assertEquals(List.of(2, 3), outcome.candidates());
  }

  @Test
  void firstVoteTieGoesToBallotWithTopSecondAndTies() {
    Table t = fiveFarmers();
    // 2 gets 3 votes, 3 and 4 get 1 each: top + second + the ones tied with the second
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2), new Vote(5, 4));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM);

    assertNull(outcome.eliminated());
    assertEquals(List.of(2, 3, 4), outcome.candidates());
    assertEquals(3, outcome.counts().get(2));
  }

  @Test
  void uniqueBallotWinnerIsEliminated() {
    Table t = table(
        1,
        List.of(seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
            seat(4, Role.FARMER, false), seat(5, Role.FARMER, true)),
        List.of());
    // candidates 2 and 3; voters are the alive non-candidates 1 and 5 (4 is dead)
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(5, 2));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes, RANDOM);

    assertEquals(2, outcome.eliminated());
    assertTrue(outcome.candidates().isEmpty());
  }

  @Test
  void ballotTieGoesToBallot2() {
    Table t = fiveFarmers();
    // candidates 2, 3, 4; voters are 1 and 5
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(5, 3));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3, 4), votes, RANDOM);

    assertNull(outcome.eliminated());
    assertEquals(List.of(2, 3), outcome.candidates());
  }

  @Test
  void ballot2TieIsDecidedByRandomAmongTied() {
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(5, 3));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.BALLOT_2, List.of(2, 3, 4), votes, new Random(42));

    assertTrue(outcome.eliminated() == 2 || outcome.eliminated() == 3);
    assertTrue(outcome.candidates().isEmpty());
  }

  @Test
  void deadPlayersVoteInTheFirstVoteButNotInBallots() {
    Table t = table(
        1,
        List.of(seat(1, Role.FARMER, false), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true)),
        List.of());
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 2));

    VoteOutcome first = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM);
    assertEquals(2, first.counts().get(2));
    assertEquals(List.of(2, 3), first.candidates());

    assertThrows(InvalidActionException.class, () -> DayResolver.vote(
        t, GameSubPhase.BALLOT_1, List.of(2, 3), List.of(new Vote(1, 2), new Vote(3, 2)), RANDOM));
  }

  @Test
  void candidatesCannotVoteInBallots() {
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(2, 3), new Vote(1, 2), new Vote(4, 2), new Vote(5, 2));

    assertThrows(InvalidActionException.class,
        () -> DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes, RANDOM));
  }

  @Test
  void missingVoterIsRejected() {
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2));

    assertThrows(InvalidActionException.class, () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM));
  }

  @Test
  void duplicateVoteIsRejected() {
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(1, 3), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2),
        new Vote(5, 2));

    assertThrows(InvalidActionException.class, () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM));
  }

  @Test
  void selfVoteIsRejected() {
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 1), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2), new Vote(5, 2));

    assertThrows(InvalidActionException.class, () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM));
  }

  @Test
  void votingForADeadSeatIsRejected() {
    Table t = table(
        1,
        List.of(seat(1, Role.FARMER, true), seat(2, Role.FARMER, false), seat(3, Role.FARMER, true)),
        List.of());
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 1));

    assertThrows(InvalidActionException.class, () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, RANDOM));
  }

  @Test
  void carpenterIsSavedOnceAndThenNot() {
    Table first = table(
        1,
        List.of(seat(1, Role.CARPENTER, true), seat(2, Role.FARMER, true), seat(3, Role.WOLF, true)),
        List.of());

    ExtraOutcome saved = DayResolver.extra(first, 1, List.of());

    assertTrue(saved.deaths().isEmpty());
    assertFalse(saved.executed());
    assertEquals(List.of(new Action(1, ActionType.LAST_CHANCE, 1)), saved.recorded());

    PastAction used = new PastAction(1, GamePhase.DAY, GameSubPhase.EXTRA, 1, ActionType.LAST_CHANCE, 1, false);
    Table second = table(
        2,
        List.of(seat(1, Role.CARPENTER, true), seat(2, Role.FARMER, true), seat(3, Role.WOLF, true)),
        List.of(used));

    ExtraOutcome dies = DayResolver.extra(second, 1, List.of());

    assertEquals(Set.of(1), dies.deaths());
    assertTrue(dies.recorded().isEmpty());
    assertTrue(dies.executed());
  }

  @Test
  void samRevengeKillsAnotherAliveSeat() {
    Table t = table(
        1,
        List.of(seat(1, Role.SAM, true), seat(2, Role.FARMER, true), seat(3, Role.WOLF, true)),
        List.of());

    ExtraOutcome out = DayResolver.extra(t, 1, List.of(new Action(1, ActionType.REVENGE, 3)));

    assertEquals(Set.of(1, 3), out.deaths());
    assertTrue(out.executed());
  }

  @Test
  void samRevengeFromAnotherSeatOrWhenSamSurvivesIsRejected() {
    Table t = table(
        1,
        List.of(seat(1, Role.SAM, true), seat(2, Role.FARMER, true), seat(3, Role.WOLF, true)),
        List.of());

    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 1, List.of(new Action(2, ActionType.REVENGE, 3))));
    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 2, List.of(new Action(1, ActionType.REVENGE, 3))));
  }

  @Test
  void anointedTodaySkipsDeadNeighboursAndWrapsAround() {
    // seats 1..6; spreader on 5; anointed 1; seat 6 (left of 1, wraps around) dead; seat 2 dead
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true),
        seat(2, Role.FARMER, false),
        seat(3, Role.FARMER, true),
        seat(4, Role.FARMER, true),
        seat(5, Role.PLAGUE_SPREADER, true),
        seat(6, Role.FARMER, false));
    PastAction plague = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 5, ActionType.PLAGUE, 1, false);

    // only the night target is anointed at dawn (no neighbours any more)
    assertEquals(Set.of(1), DayResolver.anointedToday(table(1, seats, List.of(plague))));
  }

  @Test
  void anointedRightNeighbourWrapsToTheStartOfTheTable() {
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true),
        seat(2, Role.FARMER, true),
        seat(3, Role.FARMER, true),
        seat(4, Role.PLAGUE_SPREADER, true),
        seat(5, Role.FARMER, true),
        seat(6, Role.FARMER, true));
    PastAction plague = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 4, ActionType.PLAGUE, 6, false);

    assertEquals(Set.of(6), DayResolver.anointedToday(table(1, seats, List.of(plague))));
  }

  @Test
  void dayPlagueChainPassesToTheNearestAliveNeighbours() {
    // seats 1..6 alive; spreader 6 anoints 1 at night. Killing 1 anoints its neighbours 2 and 6 (6 is left of 1)
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
        seat(4, Role.FARMER, true), seat(5, Role.FARMER, true), seat(6, Role.PLAGUE_SPREADER, true));
    PastAction night = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 6, ActionType.PLAGUE, 1, false);

    // 1 dies (plague), 2 dies (plague, the chain goes left to 6 and right to 3), 3 dies too: all three in one list
    List<Integer> deaths = DayResolver.plague(
        table(1, seats, List.of(night)),
        List.of(new Action(6, ActionType.PLAGUE, 1), new Action(6, ActionType.PLAGUE, 2), new Action(6, ActionType.PLAGUE, 3)),
        null);

    assertEquals(List.of(1, 2, 3), deaths);
  }

  @Test
  void plagueChainSkipsDeadSeatsAndWrapsAround() {
    // seat 2 is dead: from 1 the left neighbour is 6 (wrap), the right one skips 2 and is 3
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true), seat(2, Role.FARMER, false), seat(3, Role.FARMER, true),
        seat(4, Role.FARMER, true), seat(5, Role.FARMER, true), seat(6, Role.PLAGUE_SPREADER, true));
    PastAction night = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 6, ActionType.PLAGUE, 1, false);
    Table t = table(1, seats, List.of(night));

    assertEquals(Set.of(1), DayResolver.anointedToday(t));
    assertEquals(List.of(1, 6), DayResolver.plague(t, List.of(new Action(6, ActionType.PLAGUE, 1), new Action(6, ActionType.PLAGUE, 6)), null));
  }

  @Test
  void anointingFromAnotherRoundDoesNotCount() {
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
        seat(4, Role.PLAGUE_SPREADER, true));
    // round 1: spreader 4 hit 2 during the day, so 1 and 3 were anointed then; round 2 has no night plague
    PastAction dayOfRoundOne = new PastAction(1, GamePhase.DAY, GameSubPhase.VOTE, 4, ActionType.PLAGUE, 2, false);

    assertTrue(DayResolver.anointedToday(table(2, seats, List.of(dayOfRoundOne))).isEmpty());
  }

  @Test
  void plagueRejectsNonAnointedNonSpreaderAndExcludedSeat() {
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
        seat(4, Role.PLAGUE_SPREADER, true), seat(5, Role.FARMER, true));
    PastAction night = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 4, ActionType.PLAGUE, 1, false);
    Table t = table(1, seats, List.of(night));

    assertThrows(InvalidActionException.class,
        () -> DayResolver.plague(t, List.of(new Action(4, ActionType.PLAGUE, 3)), null));
    assertThrows(InvalidActionException.class,
        () -> DayResolver.plague(t, List.of(new Action(3, ActionType.PLAGUE, 1)), null));
    assertThrows(InvalidActionException.class,
        () -> DayResolver.plague(t, List.of(new Action(4, ActionType.PLAGUE, 1)), 1));
    assertThrows(InvalidActionException.class,
        () -> DayResolver.plague(t, List.of(new Action(4, ActionType.REVENGE, 1)), null));
  }

  @Test
  void extraRejectsPlagueOnTheEliminatedSeat() {
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, false), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
        seat(6, Role.PLAGUE_SPREADER, true));
    // 1 died of plague: its neighbours 6 (wrap) and 2 are anointed; 2 is then voted out in EXTRA
    PastAction dayPlague = new PastAction(1, GamePhase.DAY, GameSubPhase.VOTE, 6, ActionType.PLAGUE, 1, false);
    Table t = table(1, seats, List.of(dayPlague));

    assertEquals(Set.of(2, 6), DayResolver.anointedToday(t));
    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 2, List.of(new Action(6, ActionType.PLAGUE, 2))));
  }

  @Test
  void extraPlagueChainUsesTheEliminatedAsAnointedButUntargetable() {
    // seat 1 died of plague in VOTE: its neighbours 2 and 4 (wrap) are anointed; 2 is voted out in EXTRA
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, false), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
        seat(4, Role.PLAGUE_SPREADER, true));
    PastAction night = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 4, ActionType.PLAGUE, 1, false);
    PastAction dayPlague = new PastAction(1, GamePhase.DAY, GameSubPhase.VOTE, 4, ActionType.PLAGUE, 1, false);
    Table t = table(1, seats, List.of(night, dayPlague));

    assertEquals(Set.of(2, 4), DayResolver.anointedToday(t));
    // 4 is anointed and alive: valid. 3 is not anointed: rejected. 2 (eliminated) cannot be hit
    assertEquals(Set.of(2, 4), DayResolver.extra(t, 2, List.of(new Action(4, ActionType.PLAGUE, 4))).deaths());
    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 2, List.of(new Action(4, ActionType.PLAGUE, 3))));
    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 2, List.of(new Action(4, ActionType.PLAGUE, 2))));
  }

  @Test
  void nextCandidatesKeepsVotesOfSeatsThatDiedLater() {
    // A=2 (votes 1,2,3), B=3 (votes 4,5,6), C=4 (vote 7): candidates {A,B}; then B dies of plague in BALLOT_1
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, false),
        seat(4, Role.FARMER, true), seat(5, Role.FARMER, true), seat(6, Role.FARMER, true), seat(7, Role.FARMER, true));
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 2), new Vote(3, 2),
        new Vote(4, 3), new Vote(5, 3), new Vote(6, 3), new Vote(7, 4));

    // B's votes still count: 2 and 3 tie with 3 votes each, so only A (2) remains once the dead B is removed
    assertEquals(List.of(2), DayResolver.nextCandidates(table(1, seats, List.of()), GameSubPhase.VOTE, List.of(), votes));
  }

  @Test
  void nextCandidatesKeepsTheVoteOfABallotVoterWhoDiedLater() {
    // ballot 1 among 2 and 3: voter 1 votes 2, voter 4 votes 3 (tie). Voter 4 dies afterwards: his vote still counts
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
        seat(4, Role.FARMER, false), seat(5, Role.FARMER, true));

    assertEquals(List.of(2, 3), DayResolver.nextCandidates(
        table(1, seats, List.of()), GameSubPhase.BALLOT_1, List.of(2, 3), List.of(new Vote(1, 2), new Vote(4, 3))));
  }

  @Test
  void ballotFiltersDeadCandidates() {
    Table t = table(
        1,
        List.of(seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, true),
            seat(4, Role.FARMER, false), seat(5, Role.FARMER, true)),
        List.of());

    // candidates 2, 3, 4 (dead): voters 1 and 5, targets 2 and 3
    VoteOutcome outcome =
        DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3, 4), List.of(new Vote(1, 2), new Vote(5, 2)), RANDOM);

    assertEquals(2, outcome.eliminated());
  }

  @Test
  void oneAliveCandidateGoesToTheStakeWithoutVotes() {
    Table t = table(
        1,
        List.of(seat(1, Role.FARMER, true), seat(2, Role.FARMER, true), seat(3, Role.FARMER, false)),
        List.of());

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), List.of(), RANDOM);

    assertEquals(2, outcome.eliminated());
    assertTrue(outcome.candidates().isEmpty());
    assertThrows(InvalidActionException.class,
        () -> DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), List.of(new Vote(1, 2)), RANDOM));
  }

  @Test
  void nextCandidatesIgnoresVotesForSeatsDeadSinceTheyWereCast() {
    // seat 2 was alive when it got votes, then died; its votes no longer count
    Table t = table(
        1,
        List.of(seat(1, Role.FARMER, true), seat(2, Role.FARMER, false), seat(3, Role.FARMER, true),
            seat(4, Role.FARMER, true), seat(5, Role.FARMER, true)),
        List.of());
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 4), new Vote(4, 3), new Vote(5, 3));

    // 3 has 3 votes (2, 4, 5), 4 has 1 (3): first + second + ties with second
    assertEquals(List.of(3, 4), DayResolver.nextCandidates(t, GameSubPhase.VOTE, List.of(), votes));
  }

  @Test
  void blockedPlagueDoesNotAnoint() {
    List<Seat> seats = List.of(seat(1, Role.FARMER, true), seat(2, Role.PLAGUE_SPREADER, true),
        seat(3, Role.FARMER, true));
    PastAction blocked = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 2, ActionType.PLAGUE, 1, true);

    assertTrue(DayResolver.anointedToday(table(1, seats, List.of(blocked))).isEmpty());
  }

  @Test
  void plagueExtraOnNonAnointedIsRejected() {
    List<Seat> seats = List.of(
        seat(1, Role.FARMER, true),
        seat(2, Role.FARMER, true),
        seat(3, Role.FARMER, true),
        seat(4, Role.PLAGUE_SPREADER, true),
        seat(5, Role.FARMER, true));
    PastAction plague = new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, 4, ActionType.PLAGUE, 1, false);
    Table t = table(1, seats, List.of(plague));

    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 2, List.of(new Action(4, ActionType.PLAGUE, 3))));
    // the anointed (1) said yes: it dies, and the eliminated seat (2) too
    assertEquals(Set.of(1, 2), DayResolver.extra(t, 2, List.of(new Action(4, ActionType.PLAGUE, 1))).deaths());
  }

  @Test
  void unknownExtraTypeIsRejected() {
    Table t = fiveFarmers();

    assertThrows(InvalidActionException.class,
        () -> DayResolver.extra(t, 2, List.of(new Action(1, ActionType.MAUL, 3))));
  }
}
