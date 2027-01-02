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

  /** The stake (rule 51): the eliminated dies at once, unless the carpenter saves himself (rule 6). */
  public static StakeOutcome stake(Table table, int eliminated) {
    if (savedByCarpenter(table, eliminated)) {
      return new StakeOutcome(Set.of(), List.of(new Action(eliminated, ActionType.LAST_CHANCE, eliminated)), false);
    }
    return new StakeOutcome(Set.of(eliminated), List.of(), true);
  }

  /** EXTRA closing request: Sam's revenge (rule 9), or none. Returns the seats that die. */
  public static Set<Integer> revenge(Table table, int eliminated, List<Action> actions) {
    Set<Integer> deaths = new TreeSet<>();
    for (Action action : actions) {
      checkRevenge(table, eliminated, action, deaths.size());
      deaths.add(action.target());
    }
    return Collections.unmodifiableSet(deaths);
  }

  /** One revenge: a REVENGE of Sam (the eliminated), his first, on another alive seat. done = revenges already checked. */
  private static void checkRevenge(Table table, int eliminated, Action action, int done) {
    if (action.type() != ActionType.REVENGE) {
      throw new InvalidActionException("Action " + action.type() + " is not allowed now");
    }
    if (table.seat(eliminated).role() != Role.SAM || action.actor() != eliminated) {
      throw new InvalidActionException("Only Sam, when voted out, can take revenge");
    }
    if (done > 0) {
      throw new InvalidActionException("Sam can take revenge only once");
    }
    if (action.target() == null || action.target() == eliminated || !isAlive(table, action.target())) {
      throw new InvalidActionException("Sam's revenge needs another alive player");
    }
  }

  /** PLAGUE actions of one request, chained in order (rule 10); step is their subphase, the replay needs it. */
  public static List<Integer> plague(Table table, List<Action> actions, GameSubPhase step) {
    List<Integer> deaths = new ArrayList<>();
    Table working = table;
    for (Action action : actions) {
      checkPlague(working, action);
      Integer target = action.target();
      deaths.add(target);
      // the victim dies and the chain continues from its neighbours (any day subphase)
      working = working.with(
          target, new PastAction(table.round(), GamePhase.DAY, step, action.actor(), ActionType.PLAGUE, target, false));
    }
    return deaths;
  }

  /** One PLAGUE of the chain: it must be a PLAGUE of the spreader, on an anointed of today. */
  private static void checkPlague(Table working, Action action) {
    if (action.type() != ActionType.PLAGUE) {
      throw new InvalidActionException("Action " + action.type() + " is not allowed now");
    }
    if (find(working, action.actor()).map(Seat::role).orElse(null) != Role.PLAGUE_SPREADER) {
      throw new InvalidActionException("Only the plague spreader can spread the plague");
    }
    Integer target = action.target();
    if (target == null || !anointedToday(working).contains(target)) {
      throw new InvalidActionException("The plague can only hit an anointed player of today");
    }
  }

  /** The anointed of today who are alive now: the anointing replayed in the order it happened (rule 10, see README). */
  public static Set<Integer> anointedToday(Table table) {
    Set<Integer> alive = aliveAtDawn(table);
    Set<Integer> anointed = new TreeSet<>();
    Integer nightTarget = lastNightPlagueTarget(table);
    if (nightTarget != null && alive.contains(nightTarget)) {
      anointed.add(nightTarget);
    }
    Set<Integer> stakeVictims = stakeVictims(table);
    for (PastAction past : dayPlagues(table)) {
      if (past.subphase() == GameSubPhase.EXTRA) {
        alive.removeAll(stakeVictims);
      }
      alive.remove(past.target());
      anointed.addAll(nearestAlive(table.seats(), alive, past.target()));
    }
    anointed.removeIf(seat -> !isAlive(table, seat));
    return Collections.unmodifiableSet(anointed);
  }

  /** The seats alive at dawn: alive now, plus the ones that died today during the day (not in the night). */
  private static Set<Integer> aliveAtDawn(Table table) {
    Set<Integer> alive = new HashSet<>();
    for (Seat s : table.seats()) {
      boolean diedToday = s.deathRound() != null && s.deathRound() == table.round() && s.deathSubphase() != GameSubPhase.NIGHT;
      if (s.alive() || diedToday) {
        alive.add(s.seat());
      }
    }
    return alive;
  }

  /** The seats that died at the stake of this round: died in EXTRA, and not by an EXTRA plague (the saved carpenter). */
  private static Set<Integer> stakeVictims(Table table) {
    Set<Integer> plagueInExtra = new HashSet<>();
    for (PastAction past : dayPlagues(table)) {
      if (past.subphase() == GameSubPhase.EXTRA) plagueInExtra.add(past.target());
    }
    Set<Integer> victims = new HashSet<>();
    for (Seat s : table.seats()) {
      boolean diedInExtra = s.deathRound() != null && s.deathRound() == table.round() && s.deathSubphase() == GameSubPhase.EXTRA;
      if (diedInExtra && !plagueInExtra.contains(s.seat())) victims.add(s.seat());
    }
    return victims;
  }

  /** The PLAGUE actions of the day of this round, in history order. */
  private static List<PastAction> dayPlagues(Table table) {
    return table.history().stream()
        .filter(past -> past.round() == table.round() && past.phase() == GamePhase.DAY && past.type() == ActionType.PLAGUE)
        .toList();
  }

  /** The seat the last PLAGUE of tonight reached, if the blocker and the invitation did not stop it; else null. */
  private static Integer lastNightPlagueTarget(Table table) {
    Integer nightTarget = null;
    for (PastAction past : table.history()) {
      if (past.round() == table.round()
          && past.phase() == GamePhase.NIGHT
          && past.subphase() == GameSubPhase.NIGHT
          && past.type() == ActionType.PLAGUE
          && !past.blocked()
          && past.outcome() == null) {
        nightTarget = past.landed();
      }
    }
    return nightTarget;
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

  /** True if more than one seat has the most votes. */
  public static boolean tied(Map<Integer, Integer> counts) {
    return !counts.isEmpty() && topTied(counts).size() > 1;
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

  /** The nearest seat of alive on each side of seat (circular table, the seat itself skipped). */
  private static List<Integer> nearestAlive(List<Seat> seats, Set<Integer> alive, int seat) {
    int index = 0;
    while (seats.get(index).seat() != seat) {
      index++;
    }
    List<Integer> result = new ArrayList<>();
    for (int step : new int[] {-1, 1}) {
      for (int k = 1; k < seats.size(); k++) {
        int candidate = seats.get(Math.floorMod(index + k * step, seats.size())).seat();
        if (alive.contains(candidate)) {
          result.add(candidate);
          break;
        }
      }
    }
    return result;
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
