package dev.busato.lupus.engine;

import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** The day: the vote, the ballots and the actions after the stake. Pure logic, no persistence. */
public final class DayResolver {

  private DayResolver() {}

  /**
   * One voting step. step = VOTE (candidates ignored), BALLOT_1 or BALLOT_2 (candidates = the previous outcome's).
   * Throws InvalidActionException if the votes are not valid for the step.
   */
  public static VoteOutcome vote(
      Table table, GameSubPhase step, List<Integer> candidates, List<Vote> votes, Random random) {
    return switch (step) {
      case VOTE -> firstVote(table, votes);
      case BALLOT_1, BALLOT_2 -> ballot(table, step, candidates, votes, random);
      default -> throw new IllegalArgumentException("Not a voting step: " + step);
    };
  }

  /** The EXTRA step after the stake. extras = actions sent by the master: Sam's REVENGE, PLAGUE on an anointed. */
  public static ExtraOutcome extra(Table table, int eliminated, List<Action> extras) {
    Set<Integer> deaths = new TreeSet<>();
    List<Action> recorded = new ArrayList<>();

    // rule 6: the carpenter saves himself once, automatically
    boolean saved = savedByCarpenter(table, eliminated);
    if (saved) {
      recorded.add(new Action(eliminated, ActionType.LAST_CHANCE, eliminated));
    } else {
      deaths.add(eliminated);
    }

    List<Action> plagues = applyExtras(table, eliminated, extras, deaths);
    deaths.addAll(plague(table, plagues, eliminated));
    return new ExtraOutcome(Collections.unmodifiableSet(deaths), List.copyOf(recorded), !saved);
  }

  /** Applies the revenges to the deaths and returns the PLAGUE actions, which are resolved afterwards. */
  private static List<Action> applyExtras(Table table, int eliminated, List<Action> extras, Set<Integer> deaths) {
    List<Action> plagues = new ArrayList<>();
    int revenges = 0;
    for (Action extra : extras) {
      switch (extra.type()) {
        case REVENGE -> {
          revenges++;
          revenge(table, eliminated, extra, revenges, deaths);
        }
        // section 4.20: the plague spreader (even if voted out) kills an anointed who said yes or no
        case PLAGUE -> plagues.add(extra);
        default -> throw new InvalidActionException("Action " + extra.type() + " is not allowed after the vote");
      }
    }
    return plagues;
  }

  /** Rule 9: Sam, when he is voted out, kills one other alive seat, once. nth = the number of this revenge. */
  private static void revenge(Table table, int eliminated, Action extra, int nth, Set<Integer> deaths) {
    Seat victim = table.seat(eliminated);
    if (victim.role() != Role.SAM || extra.actor() != eliminated) {
      throw new InvalidActionException("Only Sam, when voted out, can take revenge");
    }
    if (nth > 1) {
      throw new InvalidActionException("Sam can take revenge only once");
    }
    if (extra.target() == null || extra.target() == eliminated || !isAlive(table, extra.target())) {
      throw new InvalidActionException("Sam's revenge needs another alive player");
    }
    deaths.add(extra.target());
  }

  /** PLAGUE actions sent during the day, applied one after the other (the chain). excluded = a seat that cannot be hit (the eliminated in EXTRA), or null. Returns the seats that die, in order. Throws InvalidActionException if an action is not a valid PLAGUE. */
  public static List<Integer> plague(Table table, List<Action> actions, Integer excluded) {
    List<Integer> deaths = new ArrayList<>();
    Table working = table;
    for (Action action : actions) {
      checkPlague(working, action, excluded);
      Integer target = action.target();
      deaths.add(target);
      // the victim dies and the chain continues from its neighbours (any day subphase)
      working = working.with(
          target, new PastAction(table.round(), GamePhase.DAY, GameSubPhase.VOTE, action.actor(), ActionType.PLAGUE, target, false));
    }
    return deaths;
  }

  /** One PLAGUE of the chain: it must be a PLAGUE of the spreader, on an anointed of today who is not excluded. */
  private static void checkPlague(Table working, Action action, Integer excluded) {
    if (action.type() != ActionType.PLAGUE) {
      throw new InvalidActionException("Action " + action.type() + " is not allowed now");
    }
    if (find(working, action.actor()).map(Seat::role).orElse(null) != Role.PLAGUE_SPREADER) {
      throw new InvalidActionException("Only the plague spreader can spread the plague");
    }
    Integer target = action.target();
    if (target == null || Objects.equals(target, excluded) || !anointedToday(working).contains(target)) {
      throw new InvalidActionException("The plague can only hit an anointed player of today");
    }
  }

  /**
   * The anointed of today: last night's non-blocked PLAGUE target, plus the nearest ALIVE seat on each side of
   * every plague victim of this round (rule 10, the chain). Only alive seats.
   */
  public static Set<Integer> anointedToday(Table table) {
    Set<Integer> result = new TreeSet<>();
    Integer nightTarget = lastNightPlagueTarget(table);
    if (nightTarget != null) {
      result.add(nightTarget);
    }
    result.addAll(neighboursOfDayPlagues(table));
    result.removeIf(seat -> !isAlive(table, seat));
    return Collections.unmodifiableSet(result);
  }

  /** The target of the last PLAGUE of tonight that the blocker did not stop, or null. */
  private static Integer lastNightPlagueTarget(Table table) {
    Integer nightTarget = null;
    for (PastAction past : table.history()) {
      if (past.round() == table.round()
          && past.phase() == GamePhase.NIGHT
          && past.subphase() == GameSubPhase.NIGHT
          && past.type() == ActionType.PLAGUE
          && !past.blocked()) {
        nightTarget = past.target();
      }
    }
    return nightTarget;
  }

  /** The nearest alive seats around the victims of this round's day plagues (rule 10). */
  private static List<Integer> neighboursOfDayPlagues(Table table) {
    // neighbours from the current alive state: before EXTRA the only day deaths are plague deaths, which pass the anointing on, so the result is the same
    List<Integer> neighbours = new ArrayList<>();
    for (PastAction past : table.history()) {
      if (past.round() == table.round() && past.phase() == GamePhase.DAY && past.type() == ActionType.PLAGUE) {
        neighbours.addAll(aliveNeighbours(table, past.target()));
      }
    }
    return neighbours;
  }

  /** Who votes in this step: VOTE = every seat (dead too); ballots = alive seats that are not candidates. */
  public static List<Integer> voters(Table table, GameSubPhase step, List<Integer> candidates) {
    return table.seats().stream()
        .filter(s -> step == GameSubPhase.VOTE || (s.alive() && !candidates.contains(s.seat())))
        .map(Seat::seat)
        .toList();
  }

  /** Who can be voted: VOTE = alive seats; ballots = the alive candidates. */
  public static List<Integer> targets(Table table, GameSubPhase step, List<Integer> candidates) {
    return table.seats().stream()
        .filter(s -> s.alive() && (step == GameSubPhase.VOTE || candidates.contains(s.seat())))
        .map(Seat::seat)
        .toList();
  }

  /**
   * The candidates of the step AFTER step (VOTE -> ballot 1, BALLOT_1 -> ballot 2), recomputed from the votes already
   * saved. Every saved vote counts as it was cast (a seat that died later keeps its vote); only the result loses the
   * seats that are dead now. Empty if the step eliminates someone. step = VOTE or BALLOT_1.
   */
  public static List<Integer> nextCandidates(Table table, GameSubPhase step, List<Integer> candidates, List<Vote> votes) {
    if (step != GameSubPhase.VOTE && step != GameSubPhase.BALLOT_1) {
      throw new IllegalArgumentException("No step after " + step);
    }
    Map<Integer, Integer> counts = nextVoteCounts(step, candidates, votes);
    if (counts.isEmpty()) return List.of();
    List<Integer> next;
    if (step == GameSubPhase.VOTE) {
      next = voteCandidates(counts);
    } else {
      List<Integer> top = topTied(counts);
      next = top.size() == 1 ? List.of() : top;
    }
    return next.stream().filter(s -> isAlive(table, s)).toList();
  }

  /** The votes that count for the step after step: all of VOTE's, only the candidates' of BALLOT_1 (each candidate starts at 0). */
  private static Map<Integer, Integer> nextVoteCounts(GameSubPhase step, List<Integer> candidates, List<Vote> votes) {
    Map<Integer, Integer> counts = new TreeMap<>();
    if (step == GameSubPhase.BALLOT_1) candidates.forEach(c -> counts.put(c, 0));
    for (Vote vote : votes) {
      if (step == GameSubPhase.VOTE || candidates.contains(vote.target())) {
        counts.merge(vote.target(), 1, Integer::sum);
      }
    }
    return counts;
  }

  /** §6.2 votesResult for the first vote. */
  private static VoteOutcome firstVote(Table table, List<Vote> votes) {
    Map<Integer, Integer> counts =
        tally(voters(table, GameSubPhase.VOTE, List.of()), targets(table, GameSubPhase.VOTE, List.of()), votes);
    List<Integer> next = voteCandidates(counts);
    if (next.isEmpty()) {
      return new VoteOutcome(topTied(counts).get(0), List.of(), counts);
    }
    return new VoteOutcome(null, next, counts);
  }

  /**
   * The VOTE rule: first + second + everyone tied with the second (the old code's rule; can be more than two).
   * Empty if the second has no vote: the first goes to the stake.
   */
  private static List<Integer> voteCandidates(Map<Integer, Integer> counts) {
    List<Integer> bySeat = new ArrayList<>(counts.keySet());
    bySeat.sort(Comparator.comparingInt((Integer s) -> counts.get(s)).reversed().thenComparingInt(s -> s));
    int first = bySeat.get(0);
    int secondVotes = bySeat.size() > 1 ? counts.get(bySeat.get(1)) : 0;
    if (secondVotes == 0) {
      return List.of();
    }
    Set<Integer> candidates = new TreeSet<>();
    candidates.add(first);
    counts.forEach((seat, n) -> {
      if (n == secondVotes) candidates.add(seat);
    });
    return List.copyOf(candidates);
  }

  /** The seats with the most votes, by seat. */
  private static List<Integer> topTied(Map<Integer, Integer> counts) {
    int max = Collections.max(counts.values());
    return counts.entrySet().stream()
        .filter(e -> e.getValue() == max)
        .map(Map.Entry::getKey)
        .toList();
  }

  /** Ballots: voters are the alive non-candidates, targets the alive candidates. */
  private static VoteOutcome ballot(
      Table table, GameSubPhase step, List<Integer> candidates, List<Vote> votes, Random random) {
    List<Integer> targets = ballotTargets(table, step, candidates);
    if (targets.size() == 1) {
      // one candidate left: no vote, it goes to the stake
      if (!votes.isEmpty()) {
        throw new InvalidActionException("Only one candidate left, no vote needed");
      }
      return new VoteOutcome(targets.get(0), List.of(), Map.of(targets.get(0), 0));
    }
    Map<Integer, Integer> counts = tally(voters(table, step, candidates), targets, votes);

    List<Integer> top = topTied(counts);
    if (top.size() == 1) {
      return new VoteOutcome(top.get(0), List.of(), counts);
    }
    if (step == GameSubPhase.BALLOT_1) {
      return new VoteOutcome(null, top, counts);
    }
    // rule 13: no stalemate, one of the tied goes to the stake
    return new VoteOutcome(top.get(random.nextInt(top.size())), List.of(), counts);
  }

  /** The alive candidates of a ballot; a ballot needs at least one. */
  private static List<Integer> ballotTargets(Table table, GameSubPhase step, List<Integer> candidates) {
    if (candidates == null || candidates.isEmpty()) {
      throw new IllegalArgumentException("A ballot needs candidates");
    }
    List<Integer> targets = targets(table, step, candidates);
    if (targets.isEmpty()) {
      throw new IllegalArgumentException("No candidate of the ballot is alive");
    }
    return targets;
  }

  /** Checks the votes against the expected voters and targets, and counts them (zeros included). */
  private static Map<Integer, Integer> tally(Collection<Integer> voters, Collection<Integer> targets, List<Vote> votes) {
    Map<Integer, Integer> counts = new TreeMap<>();
    targets.forEach(t -> counts.put(t, 0));
    Set<Integer> seen = new HashSet<>();
    for (Vote vote : votes) {
      checkVote(vote, voters, targets, seen);
      counts.merge(vote.target(), 1, Integer::sum);
    }
    checkEveryVoterVoted(voters, seen);
    return counts;
  }

  /** One vote: its voter may vote in this step and has not voted yet; its target is another seat that can be voted. */
  private static void checkVote(Vote vote, Collection<Integer> voters, Collection<Integer> targets, Set<Integer> seen) {
    if (!voters.contains(vote.voter())) {
      throw new InvalidActionException("Seat " + vote.voter() + " cannot vote in this step");
    }
    if (!seen.add(vote.voter())) {
      throw new InvalidActionException("Seat " + vote.voter() + " voted twice");
    }
    if (!targets.contains(vote.target()) || vote.target() == vote.voter()) {
      throw new InvalidActionException("Seat " + vote.voter() + " cannot vote for " + vote.target());
    }
  }

  /** Every expected voter has voted: no abstentions. */
  private static void checkEveryVoterVoted(Collection<Integer> voters, Set<Integer> seen) {
    for (int voter : voters) {
      if (!seen.contains(voter)) {
        throw new InvalidActionException("Seat " + voter + " has not voted");
      }
    }
  }

  /** The nearest alive seat on each side of a seat (left and right, circular, dead seats skipped). */
  private static List<Integer> aliveNeighbours(Table table, int seat) {
    List<Seat> seats = table.seats();
    int index = 0;
    while (seats.get(index).seat() != seat) {
      index++;
    }
    List<Integer> result = new ArrayList<>();
    for (int step : new int[] {-1, 1}) {
      Integer neighbour = nearestAlive(seats, index, step);
      if (neighbour != null) result.add(neighbour);
    }
    return result;
  }

  /** Walks from the seat in the given direction and returns the first alive seat, or null. */
  private static Integer nearestAlive(List<Seat> seats, int from, int step) {
    int n = seats.size();
    for (int k = 1; k < n; k++) {
      Seat seat = seats.get(Math.floorMod(from + k * step, n));
      if (seat.alive()) return seat.seat();
    }
    return null;
  }

  private static boolean savedByCarpenter(Table table, int seat) {
    return table.seat(seat).role() == Role.CARPENTER && !usedLastChance(table, seat);
  }

  private static boolean usedLastChance(Table table, int seat) {
    return table.history().stream()
        .anyMatch(p -> p.actor() == seat && p.type() == ActionType.LAST_CHANCE);
  }

  private static boolean isAlive(Table table, int seat) {
    return find(table, seat).map(Seat::alive).orElse(false);
  }

  private static Optional<Seat> find(Table table, int seat) {
    return table.seats().stream().filter(s -> s.seat() == seat).findFirst();
  }
}
