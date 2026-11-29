package dev.busato.lupus.service;

import dev.busato.lupus.dto.ActionOptionResponse;
import dev.busato.lupus.dto.ActionRequest;
import dev.busato.lupus.dto.ActionsResponse;
import dev.busato.lupus.dto.InsightResponse;
import dev.busato.lupus.dto.PlayRequest;
import dev.busato.lupus.dto.PlayResponse;
import dev.busato.lupus.dto.VoteRequest;
import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.ActionOptions;
import dev.busato.lupus.engine.DayResolver;
import dev.busato.lupus.engine.NightResolver;
import dev.busato.lupus.engine.NightResult;
import dev.busato.lupus.engine.ResolvedAction;
import dev.busato.lupus.engine.StakeOutcome;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.engine.VictoryChecker;
import dev.busato.lupus.engine.Vote;
import dev.busato.lupus.engine.VoteOutcome;
import dev.busato.lupus.exceptions.GameEndedException;
import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.WinFaction;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The master plays one step of the game: the engine validates it, the result is saved as GameAction rows
 * and the deaths are written on the seats. Every step moves the game to the next subphase.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GamePlayService {

  private final GameRepository gameRepository;
  private final GamePlayerRepository gamePlayerRepository;
  private final GameActionRepository gameActionRepository;
  private final ApplicationEventPublisher events;
  /** Picks one of the tied at the last ballot (rule 13). Not injected: only this service uses it. */
  private final Random random = new Random();

  /** Plays the current subphase of the game with the actions or votes of the request. */
  @Transactional
  public PlayResponse play(String publicId, PlayRequest request) {
    Game game = GameTables.playable(gameRepository, publicId);
    if (game.getEndedAt() != null) throw new GameEndedException();

    GameSubPhase before = game.getSubphase();
    int round = game.getRound();
    Board board = board(game);
    PlayResponse response =
        switch (before) {
          case NIGHT -> night(board, actions(board, request.actions()));
          case VOTE, BALLOT_1, BALLOT_2 -> day(board, before, request);
          case EXTRA -> extra(board, actions(board, request.actions()));
        };
    restartTimerIfMoved(game, round, before);
    // nobody listens yet: the WebSocket of the live game will
    events.publishEvent(new GameUpdatedEvent(publicId));
    log.info("Game {}: {} -> {}", publicId, before, game.getSubphase());
    return response;
  }

  /** A new subphase (or the end of the game) gets a new timer; a plague in the same subphase does not. */
  private static void restartTimerIfMoved(Game game, int round, GameSubPhase before) {
    if (game.getRound() != round || game.getSubphase() != before || game.getEndedAt() != null) {
      GameTimer.restart(game);
    }
  }

  /**
   * What the master can send now, with the targets the engine accepts (same validation as play). An ended
   * game has nothing to send: an empty list instead of 409.
   */
  @Transactional(readOnly = true)
  public ActionsResponse options(String publicId) {
    Game game = GameTables.playable(gameRepository, publicId);
    if (game.getEndedAt() != null) {
      return new ActionsResponse(game.getRound(), game.getPhase(), game.getSubphase(), List.of());
    }
    Board b = board(game);
    GameSubPhase subphase = game.getSubphase();
    List<Integer> candidates = candidates(b, subphase);
    List<ActionOptionResponse> options =
        ActionOptions.of(b.table(), subphase, game.getEliminatedSeat(), candidates).stream()
            .map(o -> new ActionOptionResponse(o.type(), names(b, o.actors()), names(b, o.targets()), o.required()))
            .toList();
    return new ActionsResponse(game.getRound(), game.getPhase(), subphase, options);
  }

  /**
   * A day step: the plague (actions) or the votes, never both in one request. The plague is a separate
   * request so the anointed die before the vote: the order is clear to the master.
   */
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
  private PlayResponse dayPlague(Board b, GameSubPhase step, List<Action> actions) {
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

  /** Validates and resolves the whole night, then moves to the day (VOTE) or ends the game. */
  private PlayResponse night(Board b, List<Action> actions) {
    NightResult result = NightResolver.resolve(b.table(), actions);
    saveNight(b, result);
    kill(b, result.deaths(), GamePhase.NIGHT, GameSubPhase.NIGHT);
    // the morning check sees tonight's actions (rule 45): the log is read again
    Board fresh = reload(b);
    endNight(fresh);
    return respond(
        fresh, names(fresh, result.deaths()), null, List.of(), insightsOf(fresh, result), names(fresh, result.toldBlocked()));
  }

  /** Logs every night action, with the flag that tells whether the blocker stopped it. */
  private void saveNight(Board b, NightResult result) {
    for (ResolvedAction r : result.actions()) {
      Action a = r.action();
      save(b, GamePhase.NIGHT, GameSubPhase.NIGHT, a.type(), a.actor(), a.target(), r.blocked());
    }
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

  /** One voting step (VOTE, BALLOT_1, BALLOT_2): the vote that elects the eliminated is the stake, a tie goes on. */
  private PlayResponse vote(Board b, GameSubPhase step, List<Vote> votes) {
    Game game = b.game();
    VoteOutcome outcome = DayResolver.vote(b.table(), step, candidates(b, step), votes, random);
    for (Vote v : votes) {
      save(b, GamePhase.DAY, step, ActionType.VOTE, v.voter(), v.target(), false);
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
  private PlayResponse plagueAfterStake(Board b, List<Action> actions) {
    Game game = b.game();
    List<Integer> deaths = DayResolver.plague(b.table(), actions, GameSubPhase.EXTRA);
    for (Action a : actions) {
      save(b, GamePhase.DAY, GameSubPhase.EXTRA, a.type(), a.actor(), a.target(), false);
    }
    kill(b, deaths, GamePhase.DAY, GameSubPhase.EXTRA);
    VictoryChecker.check(b.table(), null).ifPresent(w -> finish(game, w));
    return respond(b, names(b, deaths), game.getEliminatedSeat(), List.of(), List.of(), List.of());
  }

  /** The closing request: Sam's revenge (rule 9), then the victory check, then the next round or the end. */
  private PlayResponse closeDay(Board b, List<Action> actions) {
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
  private List<Integer> candidates(Board b, GameSubPhase step) {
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

  /** The game as the steps see it: the seats by number, the usernames and the log (read before the step, or again by reload). */
  private record Board(
      Game game, Map<Integer, GamePlayer> bySeat, Map<String, Integer> seatOf, List<GameAction> log) {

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
  }

  /** The same board with the log read again: the actions saved in this request are in it. */
  private Board reload(Board b) {
    return new Board(b.game(), b.bySeat(), b.seatOf(), gameActionRepository.findLog(b.game()));
  }

  private Board board(Game game) {
    Map<Integer, GamePlayer> bySeat = new HashMap<>();
    Map<String, Integer> seatOf = new HashMap<>();
    for (GamePlayer gp : gamePlayerRepository.findSeats(game)) {
      bySeat.put(gp.getSeat(), gp);
      seatOf.put(gp.getPlayer().getUsername().toLowerCase(Locale.ROOT), gp.getSeat());
    }
    return new Board(game, bySeat, seatOf, gameActionRepository.findLog(game));
  }

  /** The request's actions as engine actions; a null list means none. */
  private static List<Action> actions(Board b, List<ActionRequest> requests) {
    if (requests == null) return List.of();
    return requests.stream()
        .map(r -> new Action(b.seat(r.actor()), r.type(), r.target() == null ? null : b.seat(r.target())))
        .toList();
  }

  /** The request's votes as engine votes; a null list means none. */
  private static List<Vote> votes(Board b, List<VoteRequest> requests) {
    if (requests == null) return List.of();
    return requests.stream().map(r -> new Vote(b.seat(r.voter()), b.seat(r.target()))).toList();
  }

  /** Saves one log row; the round is the game's current round (the caller changes it after the saves). */
  private void save(
      Board b,
      GamePhase phase,
      GameSubPhase subphase,
      ActionType type,
      int actor,
      Integer target,
      boolean blocked) {
    gameActionRepository.save(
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

  private static List<String> names(Board b, Collection<Integer> seats) {
    return seats.stream().map(b::name).toList();
  }

  private static PlayResponse respond(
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
