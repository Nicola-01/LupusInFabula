package dev.busato.lupus.service;

import dev.busato.lupus.dto.ActionRequest;
import dev.busato.lupus.dto.PlayRequest;
import dev.busato.lupus.dto.PlayResponse;
import dev.busato.lupus.dto.InsightResponse;
import dev.busato.lupus.dto.VoteRequest;
import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.ActionOptions;
import dev.busato.lupus.engine.DayResolver;
import dev.busato.lupus.engine.Insight;
import dev.busato.lupus.engine.NightResolver;
import dev.busato.lupus.engine.NightResult;
import dev.busato.lupus.engine.ResolvedAction;
import dev.busato.lupus.engine.Roles;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.StakeOutcome;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.engine.VictoryChecker;
import dev.busato.lupus.engine.Vote;
import dev.busato.lupus.engine.VoteOutcome;
import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The steps of a game, shared by the master's play ({@link GamePlayService}) and by MASTER_FREE
 * ({@link MasterFreeService}). Each step validates with the engine, saves its rows in the log and writes the
 * deaths on the seats. The caller is always a transaction; the steps do not open one.
 */
@Component
@RequiredArgsConstructor
class GameSteps {

  private final GamePlayerRepository gamePlayerRepository;
  private final GameActionRepository gameActionRepository;
  /** Picks one of the tied at the last ballot (rule 13), and the random votes of a timeout. */
  private final Random random = new Random();

  /** The game as the steps see it: the seats by number, the usernames and the log (read before the step; reload() reads it again). */
  record Board(Game game, Map<Integer, GamePlayer> bySeat, Map<String, Integer> seatOf, List<GameAction> log) {

    /** The engine's view of the table now: deaths applied to the entities are already visible here. */
    Table table() {
      return GameTables.of(game, bySeat.values(), log);
    }

    /** Seat of a username (case-insensitive); unknown = the request is wrong. */
    int seat(String username) {
      Integer seat = seatOf.get(username.toLowerCase(Locale.ROOT));
      if (seat == null) throw new InvalidActionException("No player " + username + " in this game");
      return seat;
    }

    String name(int seat) {
      return bySeat.get(seat).getPlayer().getUsername();
    }

    /** The seat of a logged-in player; not seated = 400 (the access check normally stops this first). */
    GamePlayer seated(UUID playerId) {
      return bySeat.values().stream()
          .filter(gp -> gp.getPlayer().getId().equals(playerId))
          .findFirst()
          .orElseThrow(() -> new InvalidActionException("You are not seated in this game"));
    }
  }

  /** The game as it is now, with the log read from the database. */
  Board board(Game game) {
    Map<Integer, GamePlayer> bySeat = new HashMap<>();
    Map<String, Integer> seatOf = new HashMap<>();
    for (GamePlayer gp : gamePlayerRepository.findSeats(game)) {
      bySeat.put(gp.getSeat(), gp);
      seatOf.put(gp.getPlayer().getUsername().toLowerCase(Locale.ROOT), gp.getSeat());
    }
    return new Board(game, bySeat, seatOf, gameActionRepository.findLog(game));
  }

  /** The same board with the log read again: the actions saved in this request are in it. */
  Board reload(Board b) {
    return new Board(b.game(), b.bySeat(), b.seatOf(), gameActionRepository.findLog(b.game()));
  }

  /** Plays the step of the given subphase with the master's request. */
  PlayResponse step(Board b, GameSubPhase before, PlayRequest request) {
    return switch (before) {
      case NIGHT -> night(b, collectiveActors(b, actions(b, request.actions())), true);
      case VOTE, BALLOT_1, BALLOT_2 -> day(b, before, request);
      case EXTRA -> extra(b, actions(b, request.actions()));
    };
  }

  /** The state of the game, unchanged: the answer of a MASTER_FREE confirmation that does not resolve the step. */
  PlayResponse waiting(Board b) {
    return respond(b, List.of(), null, candidates(b, b.game().getSubphase()), List.of(), List.of());
  }

  /**
   * Validates and resolves the night, then moves to the day (VOTE) or ends the game. complete = every
   * expected action came; false = the timer expired (MASTER_FREE), missing actions count as nothing.
   */
  PlayResponse night(Board b, List<Action> actions, boolean complete) {
    NightResult result = NightResolver.resolve(b.table(), actions, complete);
    saveNight(b, result);
    kill(b, result.deaths(), GamePhase.NIGHT, GameSubPhase.NIGHT);
    // the morning check sees tonight's actions (rule 45): the log is read again
    Board fresh = reload(b);
    endNight(fresh);
    return respond(
        fresh, names(fresh, result.deaths()), null, List.of(), insightsOf(fresh, result), names(fresh, result.toldBlocked()));
  }

  /**
   * Without an illusionist or a kamikaze the pack's maul needs no chosen wolf: every MAUL gets as actor the lowest alive
   * seat that may maul. None such: the actions stay as they are (validation rejects them). Call before any validation.
   */
  static List<Action> collectiveActors(Board b, List<Action> actions) {
    if (!collectiveMaul(b.game())) return actions;
    Table table = b.table();
    Optional<Integer> wolf =
        table.alive().stream()
            .filter(s -> Roles.of(s.role()).nightActions(table, s).contains(ActionType.MAUL))
            .map(Seat::seat)
            .findFirst();
    if (wolf.isEmpty()) return actions;
    return actions.stream()
        .map(a -> a.type() == ActionType.MAUL ? new Action(wolf.get(), ActionType.MAUL, a.target()) : a)
        .toList();
  }

  /**
   * True if the deck has neither ILLUSIONIST, KAMIKAZE, WATCHMAN, TRACKER nor INNKEEPER: the pack's maul is collective, no
   * wolf is chosen. Reads the public deck, not the living or dealt roles, which would tell the wolves who is dead or in play.
   */
  static boolean collectiveMaul(Game game) {
    return Stream.of(Role.ILLUSIONIST, Role.KAMIKAZE, Role.WATCHMAN, Role.TRACKER, Role.INNKEEPER)
        .allMatch(role -> game.getDeck().getOrDefault(role, 0) == 0);
  }

  /** Logs every night action, with the flag that tells whether the blocker stopped it and the answer it gave. */
  private void saveNight(Board b, NightResult result) {
    for (ResolvedAction r : result.actions()) {
      Action a = r.action();
      GameAction row = save(b, GamePhase.NIGHT, GameSubPhase.NIGHT, a.type(), a.actor(), a.target(), r.blocked());
      row.setSeenWolf(seenWolf(result, a));
      row.setLandedOn(r.landedOn() == null ? null : b.bySeat().get(r.landedOn()));
      row.setOutcome(r.outcome());
    }
  }

  /** The answer this action got in the morning (seer, medium, dorky); null if it got none (blocked, or not an insight). */
  private static Boolean seenWolf(NightResult result, Action a) {
    return result.insights().stream()
        .filter(i -> i.seat() == a.actor() && a.target() != null && i.target() == a.target())
        .map(Insight::wolf)
        .findFirst()
        .orElse(null);
  }

  /** The game ends if the wolves or the farmers won, otherwise the day starts with the vote. */
  private static void endNight(Board b) {
    Optional<WinFaction> winner = VictoryChecker.check(b.table(), null);
    if (winner.isPresent()) {
      finish(b.game(), winner.get());
    } else {
      b.game().setPhase(GamePhase.DAY);
      b.game().setSubphase(GameSubPhase.VOTE);
    }
  }

  /** The insights of the night, with the usernames instead of the seats. */
  private static List<InsightResponse> insightsOf(Board b, NightResult result) {
    return result.insights().stream()
        .map(i -> new InsightResponse(b.name(i.seat()), b.name(i.target()), i.wolf()))
        .toList();
  }

  /** A day step: the plague (actions) or the votes, never both in one request. */
  private PlayResponse day(Board b, GameSubPhase step, PlayRequest request) {
    boolean hasActions = request.actions() != null && !request.actions().isEmpty();
    boolean hasVotes = request.votes() != null && !request.votes().isEmpty();
    if (hasActions && hasVotes) {
      throw new InvalidActionException("Send the plague and the votes in separate requests");
    }
    if (hasActions) return dayPlague(b, step, actions(b, request.actions()));
    return vote(b, step, votes(b, request.votes()));
  }

  /**
   * The plague during the day: the anointed die now, the subphase does not change. In a ballot, if one
   * candidate is left he goes to the stake; if none is left the day ends.
   */
  PlayResponse dayPlague(Board b, GameSubPhase step, List<Action> actions) {
    Game game = b.game();
    List<Integer> deaths = DayResolver.plague(b.table(), actions, step);
    for (Action a : actions) {
      save(b, GamePhase.DAY, step, a.type(), a.actor(), a.target(), false);
    }
    kill(b, deaths, GamePhase.DAY, step);

    Optional<WinFaction> winner = VictoryChecker.check(b.table(), null);
    if (winner.isPresent()) {
      finish(game, winner.get());
      return respond(b, names(b, deaths), null, List.of(), List.of(), List.of());
    }
    return afterDayPlague(b, step, deaths);
  }

  /** The day goes on after a plague: a ballot with one candidate left sends him to EXTRA, with none the day ends. */
  private PlayResponse afterDayPlague(Board b, GameSubPhase step, List<Integer> deaths) {
    Game game = b.game();
    if (step == GameSubPhase.VOTE) {
      return respond(b, names(b, deaths), null, List.of(), List.of(), List.of());
    }
    // table() sees the new deaths: the candidates still alive are the ones left
    List<Integer> left = candidates(b, step);
    if (left.size() == 1) {
      return stake(b, left.get(0), deaths);
    }
    if (left.isEmpty()) {
      endDay(game);
    }
    return respond(b, names(b, deaths), null, left, List.of(), List.of());
  }

  /** One voting step (VOTE, BALLOT_1, BALLOT_2): the vote that elects the eliminated is the stake, a tie goes on. */
  PlayResponse vote(Board b, GameSubPhase step, List<Vote> votes) {
    Game game = b.game();
    VoteOutcome outcome = DayResolver.vote(b.table(), step, candidates(b, step), votes, random);
    for (Vote v : votes) {
      save(b, GamePhase.DAY, step, ActionType.VOTE, v.voter(), v.target(), false);
    }
    if (step == GameSubPhase.BALLOT_2 && game.getSettings().contains(GameSetting.TIE_WOLVES_WIN) && DayResolver.tied(outcome.counts())) {
      finish(game, VictoryChecker.withGambler(b.table(), WinFaction.WOLVES)); // setting TIE_WOLVES_WIN: the last tie ends the game
      return respond(b, List.of(), null, List.of(), List.of(), List.of());
    }
    if (outcome.eliminated() != null) {
      return stake(b, outcome.eliminated(), List.of());
    }
    game.setSubphase(step == GameSubPhase.VOTE ? GameSubPhase.BALLOT_1 : GameSubPhase.BALLOT_2);
    return respond(b, List.of(), null, outcome.candidates(), List.of(), List.of());
  }

  /** The stake (rule 51): the eliminated dies now, the victory is checked, EXTRA waits; earlier = the request's plague deaths. */
  private PlayResponse stake(Board b, int eliminated, List<Integer> earlier) {
    Game game = b.game();
    StakeOutcome outcome = DayResolver.stake(b.table(), eliminated);
    game.setEliminatedSeat(eliminated);
    game.setSubphase(GameSubPhase.EXTRA);
    for (Action a : outcome.recorded()) {
      save(b, GamePhase.DAY, GameSubPhase.EXTRA, a.type(), a.actor(), a.target(), false);
    }
    kill(b, outcome.deaths(), GamePhase.DAY, GameSubPhase.EXTRA);
    Integer executed = outcome.executed() ? eliminated : null;
    VictoryChecker.check(b.table(), executed).ifPresent(w -> finish(game, w));
    // nothing can happen after the stake: straight to the night (frontend-issues 15)
    if (game.getEndedAt() == null
        && ActionOptions.of(reload(b).table(), GameSubPhase.EXTRA, eliminated, List.of()).isEmpty()) {
      endDay(game);
    }
    List<Integer> deaths = new ArrayList<>(earlier);
    deaths.addAll(outcome.deaths());
    return respond(b, names(b, deaths), eliminated, List.of(), List.of(), List.of());
  }

  /** EXTRA (rule 51): a request with only PLAGUE is instant; any other (Sam's REVENGE, or none) closes the day. */
  private PlayResponse extra(Board b, List<Action> actions) {
    boolean plague = actions.stream().anyMatch(a -> a.type() == ActionType.PLAGUE);
    if (plague && actions.stream().anyMatch(a -> a.type() != ActionType.PLAGUE)) {
      throw new InvalidActionException("Send the plague and the revenge in separate requests");
    }
    return plague ? plagueAfterStake(b, actions) : closeDay(b, actions);
  }

  /** The plague after the stake: the anointed die now, the victory is checked, the subphase stays EXTRA. */
  PlayResponse plagueAfterStake(Board b, List<Action> actions) {
    Game game = b.game();
    List<Integer> deaths = DayResolver.plague(b.table(), actions, GameSubPhase.EXTRA);
    for (Action a : actions) {
      save(b, GamePhase.DAY, GameSubPhase.EXTRA, a.type(), a.actor(), a.target(), false);
    }
    kill(b, deaths, GamePhase.DAY, GameSubPhase.EXTRA);
    VictoryChecker.check(b.table(), null).ifPresent(w -> finish(game, w));
    return respond(b, names(b, deaths), game.getEliminatedSeat(), List.of(), List.of(), List.of());
  }

  /** The closing request: Sam's revenge (rule 9; none = empty list), then the victory check, then the next round or the end. */
  PlayResponse closeDay(Board b, List<Action> actions) {
    Game game = b.game();
    int eliminated = game.getEliminatedSeat();
    Set<Integer> deaths = DayResolver.revenge(b.table(), eliminated, actions);
    for (Action a : actions) {
      save(b, GamePhase.DAY, GameSubPhase.EXTRA, a.type(), a.actor(), a.target(), false);
    }
    kill(b, deaths, GamePhase.DAY, GameSubPhase.EXTRA);
    Optional<WinFaction> winner = VictoryChecker.check(b.table(), null);
    if (winner.isPresent()) {
      finish(game, winner.get());
    } else {
      endDay(game);
    }
    return respond(b, names(b, deaths), eliminated, List.of(), List.of(), List.of());
  }

  /** The day is over: the next round starts with the night. */
  private static void endDay(Game game) {
    game.setRound(game.getRound() + 1);
    game.setPhase(GamePhase.NIGHT);
    game.setSubphase(GameSubPhase.NIGHT);
    game.setEliminatedSeat(null);
  }

  /**
   * The targets of a ballot. Rebuilt from the votes already saved: the engine is deterministic up to the
   * last ballot, so BALLOT_2 needs the candidates of BALLOT_1 and so on.
   */
  List<Integer> candidates(Board b, GameSubPhase step) {
    return switch (step) {
      case BALLOT_1 ->
          DayResolver.nextCandidates(b.table(), GameSubPhase.VOTE, List.of(), savedVotes(b, GameSubPhase.VOTE));
      case BALLOT_2 ->
          DayResolver.nextCandidates(
              b.table(),
              GameSubPhase.BALLOT_1,
              candidates(b, GameSubPhase.BALLOT_1),
              savedVotes(b, GameSubPhase.BALLOT_1));
      default -> List.of();
    };
  }

  /** The votes of this round in the given subphase, from the log. */
  private static List<Vote> savedVotes(Board b, GameSubPhase step) {
    return b.log().stream()
        .filter(a -> a.getRound() == b.game().getRound()
            && a.getPhase() == GamePhase.DAY
            && a.getSubphase() == step
            && a.getType() == ActionType.VOTE)
        .map(a -> new Vote(a.getActor().getSeat(), a.getTarget().getSeat()))
        .toList();
  }

  /** Picks one of the options at random (the timeout's random vote, the tie of rule 13 is in DayResolver). */
  Integer pick(List<Integer> options) {
    return options.get(random.nextInt(options.size()));
  }

  /** The request's actions as engine actions, actors and targets by username; a null list means none. */
  static List<Action> actions(Board b, List<ActionRequest> requests) {
    if (requests == null) return List.of();
    return requests.stream()
        .map(r -> new Action(b.seat(r.actor()), r.type(), r.target() == null ? null : b.seat(r.target())))
        .toList();
  }

  /** The request's votes as engine votes; a null list means none. */
  static List<Vote> votes(Board b, List<VoteRequest> requests) {
    if (requests == null) return List.of();
    return requests.stream().map(r -> new Vote(b.seat(r.voter()), b.seat(r.target()))).toList();
  }

  /** Saves one log row; the round is the game's current round (the caller changes it after the saves). */
  GameAction save(
      Board b,
      GamePhase phase,
      GameSubPhase subphase,
      ActionType type,
      int actor,
      Integer target,
      boolean blocked) {
    return gameActionRepository.save(
        GameAction.builder()
            .game(b.game())
            .round(b.game().getRound())
            .phase(phase)
            .subphase(subphase)
            .type(type)
            .actor(b.bySeat().get(actor))
            .target(target == null ? null : b.bySeat().get(target))
            .blocked(blocked)
            .build());
  }

  /** Writes the deaths on the seats (the four death fields go together: see the @Check on GamePlayer). */
  private static void kill(Board b, Collection<Integer> seats, GamePhase phase, GameSubPhase subphase) {
    Instant now = Instant.now();
    for (int seat : seats) {
      GamePlayer gp = b.bySeat().get(seat);
      gp.setDeathRound(b.game().getRound());
      gp.setDeathPhase(phase);
      gp.setDeathSubphase(subphase);
      gp.setDiedAt(now);
    }
  }

  private static void finish(Game game, WinFaction winner) {
    game.setEndedAt(Instant.now());
    game.setWinner(winner);
  }

  /** Usernames of the seats, in the order given. */
  static List<String> names(Board b, Collection<Integer> seats) {
    return seats.stream().map(b::name).toList();
  }

  /** The answer of a step: deaths, the eliminated, the candidates of the next ballot, and the private answers. */
  static PlayResponse respond(
      Board b,
      List<String> deaths,
      Integer eliminated,
      List<Integer> candidates,
      List<InsightResponse> insights,
      List<String> toldBlocked) {
    Game game = b.game();
    return new PlayResponse(
        game.getRound(),
        game.getPhase(),
        game.getSubphase(),
        deaths,
        eliminated == null ? null : b.name(eliminated),
        names(b, candidates),
        insights,
        toldBlocked,
        game.getWinner());
  }
}
