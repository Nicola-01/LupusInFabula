package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DayVoteTest {

  private static Seat seat(int number, Role role, boolean alive) {
    return new Seat(number, UUID.randomUUID(), role, alive);
  }

  private static Table table(int round, List<Seat> seats, List<PastAction> history) {
    return new Table(round, seats, history, EnumSet.noneOf(GameSetting.class));
  }

  /** n farmers, seats 1..n; the seats listed in dead are dead. */
  private static Table farmers(int n, int... dead) {
    List<Seat> seats = new ArrayList<>();
    for (int i = 1; i <= n; i++) {
      final int number = i;
      boolean alive = IntStream.of(dead).noneMatch(d -> d == number);
      seats.add(seat(i, Role.FARMER, alive));
    }
    return table(1, seats, List.of());
  }

  /** Five farmers, seats 1..5, all alive. */
  private static Table fiveFarmers() {
    return farmers(5);
  }

  @Test
  void twoTiedAtTheTop() {
    // VOTE rule (§6.2): first + second + everyone tied with the second; here 1 and 2 have two votes each
    Table t = farmers(4);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 1), new Vote(3, 1), new Vote(4, 2));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1));

    assertNull(outcome.eliminated());
    assertEquals(List.of(1, 2), outcome.candidates());
  }

  @Test
  void threeTiedAtTheTop() {
    // VOTE rule (§6.2): 1, 2 and 3 have two votes each, so all three are candidates
    Table t = farmers(6);
    List<Vote> votes = List.of(
        new Vote(1, 2), new Vote(2, 3), new Vote(3, 1), new Vote(4, 1), new Vote(5, 2), new Vote(6, 3));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1));

    assertNull(outcome.eliminated());
    assertEquals(List.of(1, 2, 3), outcome.candidates());
  }

  @Test
  void fourTiedAtTheTop() {
    // VOTE rule (§6.2): every seat has one vote, so all four are candidates
    Table t = farmers(4);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 4), new Vote(4, 1));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1));

    assertNull(outcome.eliminated());
    assertEquals(List.of(1, 2, 3, 4), outcome.candidates());
  }

  @Test
  void topPlusThreeTiedSeconds() {
    // VOTE rule (§6.2): 2 has three votes; 3, 4, 5 and 7 have one each (the second), so all of them join the candidates
    Table t = farmers(7);
    List<Vote> votes = List.of(
        new Vote(1, 2),
        new Vote(3, 2),
        new Vote(5, 2),
        new Vote(2, 3),
        new Vote(4, 5),
        new Vote(6, 7),
        new Vote(7, 4));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1));

    assertEquals(3, outcome.counts().get(2));
    assertEquals(1, outcome.counts().get(3));
    assertEquals(1, outcome.counts().get(4));
    assertEquals(1, outcome.counts().get(5));
    assertEquals(1, outcome.counts().get(7));
    assertNull(outcome.eliminated());
    assertEquals(List.of(2, 3, 4, 5, 7), outcome.candidates());
  }

  @Test
  void deadSeatsVoteInTheFirstVote() {
    // VOTE rule: every seat votes, dead ones too (seats 4 and 5 are dead and still cast a vote)
    Table t = farmers(5, 4, 5);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2), new Vote(5, 3));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1));

    assertNull(outcome.eliminated());
    assertEquals(List.of(2, 3), outcome.candidates());
    assertEquals(3, outcome.counts().get(2));
    assertEquals(2, outcome.counts().get(3));
  }

  @Test
  void deadSeatMissingFromTheFirstVoteThrows() {
    // VOTE rule: nobody may be missing, a dead seat included
    Table t = farmers(5, 4, 5);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 2), new Vote(4, 2));

    assertThrows(
        InvalidActionException.class, () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1)));
  }

  @Test
  void voteForUnknownSeatOrUnknownVoterThrows() {
    // votes must target a seat of the table and come from a seat of the table
    Table t = fiveFarmers();
    List<Vote> unknownTarget = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 1), new Vote(4, 2), new Vote(5, 99));
    List<Vote> unknownVoter = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 1), new Vote(4, 2), new Vote(5, 1), new Vote(99, 1));

    assertThrows(
        InvalidActionException.class,
        () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), unknownTarget, new Random(1)));
    assertThrows(
        InvalidActionException.class,
        () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), unknownVoter, new Random(1)));
  }

  @Test
  void extraVoteBeyondTheVotersThrows() {
    // old bug B17: a seat that already voted cannot vote a second time
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(2, 3), new Vote(3, 1), new Vote(4, 2), new Vote(5, 1), new Vote(1, 3));

    assertThrows(
        InvalidActionException.class, () -> DayResolver.vote(t, GameSubPhase.VOTE, List.of(), votes, new Random(1)));
  }

  @Test
  void singleBallotVoterDecides() {
    // old bug B19: the only voter of a ballot decides alone; the unique top goes to the stake
    Table t = farmers(5, 4, 5);
    List<Vote> votes = List.of(new Vote(1, 2));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes, new Random(1));

    assertEquals(2, outcome.eliminated());
  }

  @Test
  void ballotCountsIncludeZeros() {
    // ballot: a candidate with no votes is still counted, with 0
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(4, 2), new Vote(5, 2));

    VoteOutcome outcome = DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes, new Random(1));

    assertEquals(2, outcome.eliminated());
    assertEquals(0, outcome.counts().get(3));
  }

  @Test
  void ballotVoteForANonCandidateThrows() {
    // ballot: the targets are the alive candidates only
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 4), new Vote(4, 2), new Vote(5, 2));

    assertThrows(
        InvalidActionException.class,
        () -> DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes, new Random(1)));
  }

  @Test
  void ballot2UniqueTopNeedsNoDraw() {
    // rule 13 applies only to a tie: a unique top in BALLOT_2 goes to the stake whatever the random
    Table t = fiveFarmers();
    List<Vote> votes = List.of(new Vote(1, 3), new Vote(4, 3), new Vote(5, 2));

    assertEquals(3, DayResolver.vote(t, GameSubPhase.BALLOT_2, List.of(2, 3), votes, new Random(1)).eliminated());
    assertEquals(3, DayResolver.vote(t, GameSubPhase.BALLOT_2, List.of(2, 3), votes, new Random(2)).eliminated());
  }

  @Test
  void ballot2TieIsASeededDraw() {
    // rule 13: a tie in BALLOT_2 is drawn at random among the tied
    Table t = farmers(5, 5);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(4, 3));

    Integer eliminated = DayResolver.vote(t, GameSubPhase.BALLOT_2, List.of(2, 3), votes, new Random(7)).eliminated();
    assertEquals(List.of(2, 3).get(new Random(7).nextInt(2)), eliminated);

    Set<Integer> seen = new HashSet<>();
    // shortcut: plain seeds 0..49 all give nextInt(2) == 1 in java.util.Random (weak low seeds), so the seed is scrambled
    for (long seed = 0; seed < 50; seed++) {
      seen.add(DayResolver.vote(t, GameSubPhase.BALLOT_2, List.of(2, 3), votes, new Random(seed * 0x9E3779B97F4A7C15L)).eliminated());
    }
    assertEquals(Set.of(2, 3), seen);
  }

  @Test
  void noVotersBallotEndsInATieAndBallot2Draws() {
    // rule 25 (old bug B15): when every alive seat is a candidate nobody votes; the ballot ends in a tie at 0
    Table t = farmers(6, 4, 5, 6);
    List<Vote> firstVotes = List.of(
        new Vote(1, 2), new Vote(2, 3), new Vote(3, 1), new Vote(4, 1), new Vote(5, 2), new Vote(6, 3));
    assertEquals(List.of(1, 2, 3), DayResolver.vote(t, GameSubPhase.VOTE, List.of(), firstVotes, new Random(1)).candidates());

    VoteOutcome ballot1 = DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(1, 2, 3), List.of(), new Random(1));
    assertNull(ballot1.eliminated());
    assertEquals(List.of(1, 2, 3), ballot1.candidates());
    assertEquals(Map.of(1, 0, 2, 0, 3, 0), ballot1.counts());

    VoteOutcome ballot2 = DayResolver.vote(t, GameSubPhase.BALLOT_2, List.of(1, 2, 3), List.of(), new Random(42));
    assertEquals(List.of(1, 2, 3).get(new Random(42).nextInt(3)), ballot2.eliminated());
  }

  @Test
  void ballotWithVotesWhenNoVoterExistsThrows() {
    // rule 25: with no voter, a candidate cannot vote in the ballot
    Table t = farmers(6, 4, 5, 6);

    assertThrows(
        InvalidActionException.class,
        () -> DayResolver.vote(t, GameSubPhase.BALLOT_1, List.of(1, 2, 3), List.of(new Vote(1, 2)), new Random(1)));
  }

  @Test
  void nextCandidatesDropsADeadCandidateWithoutRecount() {
    // rule 48: a candidate who died after the VOTE leaves the candidates; the votes are not recounted
    Table t = farmers(7);
    List<Vote> votes = List.of(
        new Vote(2, 1), new Vote(3, 1), new Vote(4, 1), new Vote(1, 2), new Vote(5, 2), new Vote(6, 3), new Vote(7, 4));
    assertEquals(List.of(1, 2), DayResolver.nextCandidates(t, GameSubPhase.VOTE, List.of(), votes));

    Table withSeat2Dead = farmers(7, 2);
    assertEquals(List.of(1), DayResolver.nextCandidates(withSeat2Dead, GameSubPhase.VOTE, List.of(), votes));
  }

  @Test
  void nextCandidatesAfterBallot1Tie() {
    // ballot 1 tie (2 and 3 with two votes each) goes to BALLOT_2 with both; if 3 died, only 2 remains
    Table t = farmers(6);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(4, 3), new Vote(5, 2), new Vote(6, 3));
    assertEquals(List.of(2, 3), DayResolver.nextCandidates(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes));

    Table withSeat3Dead = farmers(6, 3);
    assertEquals(List.of(2), DayResolver.nextCandidates(withSeat3Dead, GameSubPhase.BALLOT_1, List.of(2, 3), votes));
  }

  @Test
  void nextCandidatesAfterBallot1UniqueIsEmpty() {
    // ballot 1 unique top (2 with three votes) goes to the stake: no next candidates
    Table t = farmers(6);
    List<Vote> votes = List.of(new Vote(1, 2), new Vote(4, 2), new Vote(5, 2), new Vote(6, 3));

    List<Integer> next = DayResolver.nextCandidates(t, GameSubPhase.BALLOT_1, List.of(2, 3), votes);
    assertTrue(next.isEmpty());
  }
}
