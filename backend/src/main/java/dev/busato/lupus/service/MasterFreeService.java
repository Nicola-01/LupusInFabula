package dev.busato.lupus.service;

import dev.busato.lupus.dto.ActionOptionResponse;
import dev.busato.lupus.dto.ActionsResponse;
import dev.busato.lupus.dto.PendingResponse;
import dev.busato.lupus.dto.PlagueReportResponse;
import dev.busato.lupus.dto.PlayRequest;
import dev.busato.lupus.dto.PlayResponse;
import dev.busato.lupus.engine.Action;
import dev.busato.lupus.engine.ActionOption;
import dev.busato.lupus.engine.ActionOptions;
import dev.busato.lupus.engine.DayResolver;
import dev.busato.lupus.engine.NightResolver;
import dev.busato.lupus.engine.Roles;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.engine.Vote;
import dev.busato.lupus.exceptions.ConflictException;
import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.PendingAction;
import dev.busato.lupus.model.Player;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.PendingActionRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * MASTER_FREE (rules.md 12, A-D): no master plays, each seated player sends his own actions. A POST is a
 * confirmation, kept in {@code pending_action}; the step resolves when the last required one arrives, with
 * the same steps the master uses ({@link GameSteps}). Answers never carry private data.
 */
@Service
@RequiredArgsConstructor
public class MasterFreeService {

  /** The pack's attacks: the only night actions the pack confirms together. */
  private static final Set<ActionType> PACK_ATTACKS = EnumSet.of(ActionType.MAUL, ActionType.EXPLORE, ActionType.RAGE);

  private final GameSteps steps;
  private final PendingActionRepository pendingActions;

  /** One confirmation from a seated player; resolves the step if it was the last one needed. */
  @Transactional
  public PlayResponse play(Game game, PlayRequest request, UUID me) {
    GameSubPhase before = game.getSubphase();
    int round = game.getRound();
    GameSteps.Board b = steps.board(game);
    GamePlayer sender = b.seated(me);
    PlayResponse response =
        switch (before) {
          case NIGHT -> confirmNight(b, sender, GameSteps.actions(b, request.actions()));
          case VOTE, BALLOT_1, BALLOT_2 -> confirmDay(b, before, sender, request);
          case EXTRA -> confirmExtra(b, sender, GameSteps.actions(b, request.actions()));
        };
    return settle(game, b, round, before, response);
  }

  /** What the player may send now, and what is pending: his own confirmations, and the pack's if he is a living member. */
  @Transactional(readOnly = true)
  public ActionsResponse options(Game game, UUID me) {
    GameSteps.Board b = steps.board(game);
    if (game.getEndedAt() != null) {
      return new ActionsResponse(game.getRound(), game.getPhase(), game.getSubphase(), List.of(), List.of(), List.of(), List.of(), 0, 0);
    }
    Table table = b.table();
    Seat mine = table.seat(b.seated(me).getSeat());
    GameSubPhase subphase = game.getSubphase();
    List<PendingAction> rows = rows(b);
    boolean collective = GameSteps.collectiveMaul(game) && !attackerDecides(game, table);
    List<ActionOptionResponse> actions =
        subphase == GameSubPhase.NIGHT && sleeps(table, mine)
            ? List.of(new ActionOptionResponse(ActionType.SLEEP, GameSteps.names(b, List.of(mine.seat())), List.of(), true, false, 1))
            : ActionOptions.of(table, subphase, game.getEliminatedSeat(), steps.candidates(b, subphase)).stream()
                .map(o -> o.type() == ActionType.PLAGUE && subphase != GameSubPhase.NIGHT ? anyLivingReports(o, table, mine) : o)
                .filter(o -> offeredTo(o, table, mine) && (o.type() != ActionType.PLAGUE || !o.targets().isEmpty()))
                .map(o -> new ActionOptionResponse(
                    o.type(),
                    GameSteps.names(b, o.actors()),
                    GameSteps.names(b, o.targets()),
                    o.required(),
                    o.type() == ActionType.MAUL && collective,
                    o.count()))
                .toList();
    boolean seesPack = mine.alive() && table.inPack(mine);
    List<String> pack =
        subphase == GameSubPhase.NIGHT && seesPack && NightResolver.packMayAttack(table)
            ? GameSteps.names(b, table.alive().stream().filter(table::inPack).map(Seat::seat).toList())
            : List.of();
    List<PendingResponse> pending =
        rows.stream()
            .filter(r -> r.getSender().getSeat() == mine.seat() || (seesPack && packMember(table, r.getSender())))
            .map(r -> pendingResponse(b, r))
            .toList();
    List<Integer> expected = expectedSeats(b, table, subphase);
    int confirmed = (int) expected.stream().filter(seat -> hasConfirmed(game, table, rows, subphase, seat)).count();
    return new ActionsResponse(game.getRound(), game.getPhase(), subphase, actions, pending, plagueReports(b, rows, table), pack, confirmed, expected.size());
  }

  /** The living pack of a running MASTER_FREE night, username by player id: who shares the live attack draft. Empty in any other moment. */
  @Transactional(readOnly = true)
  public Map<UUID, String> packTonight(Game game) {
    if (game.getEndedAt() != null || game.getSubphase() != GameSubPhase.NIGHT || !game.getSettings().contains(GameSetting.MASTER_FREE)) {
      return Map.of();
    }
    GameSteps.Board b = steps.board(game);
    Table table = b.table();
    return table.alive().stream()
        .filter(table::inPack)
        .map(s -> b.bySeat().get(s.seat()).getPlayer())
        .collect(Collectors.toMap(Player::getId, Player::getUsername));
  }

  /**
   * The live draft of a vote (rules.md I): the username of {@code me} if he may vote in the step open now for
   * {@code target} (a username, null = no choice yet), empty otherwise. Nothing is saved: the POST still decides.
   */
  @Transactional(readOnly = true)
  public Optional<String> draftVoter(Game game, UUID me, String target) {
    GameSubPhase step = game.getSubphase();
    if (game.getEndedAt() != null
        || !game.getSettings().contains(GameSetting.MASTER_FREE)
        || (step != GameSubPhase.VOTE && step != GameSubPhase.BALLOT_1 && step != GameSubPhase.BALLOT_2)) {
      return Optional.empty();
    }
    GameSteps.Board b = steps.board(game);
    // not `seated(me)`: that one throws, and a spectator's draft is only ignored
    Optional<GamePlayer> sender = b.bySeat().values().stream().filter(gp -> gp.getPlayer().getId().equals(me)).findFirst();
    if (sender.isEmpty()) return Optional.empty();
    Table table = b.table();
    List<Integer> candidates = steps.candidates(b, step);
    int seat = sender.get().getSeat();
    if (!DayResolver.voters(table, step, candidates).contains(seat)) return Optional.empty();
    if (target != null) {
      Integer targetSeat = b.seatOf().get(target.toLowerCase(Locale.ROOT));
      if (targetSeat == null || targetSeat == seat || !DayResolver.targets(table, step, candidates).contains(targetSeat)) {
        return Optional.empty();
      }
    }
    return Optional.of(sender.get().getPlayer().getUsername());
  }

  /**
   * The timer ran out (rules.md MASTER_FREE C): the step resolves now with what was sent. Night: missing
   * actions do nothing, a pack without agreement does not attack. Day: a random valid vote for each voter who
   * did not vote. The backend checks the deadline itself; no job runs at the deadline.
   */
  @Transactional
  public PlayResponse timeout(Game game) {
    Instant deadline = game.getDeadline();
    if (deadline == null) throw new InvalidActionException("No timer is running");
    if (deadline.isAfter(Instant.now())) throw new InvalidActionException("The timer has not expired yet");
    GameSubPhase before = game.getSubphase();
    int round = game.getRound();
    GameSteps.Board b = steps.board(game);
    PlayResponse response =
        switch (before) {
          case NIGHT -> steps.night(b, nightActions(b), false);
          case VOTE, BALLOT_1, BALLOT_2 -> steps.vote(b, before, votesWithRandom(b, before));
          case EXTRA -> steps.closeDay(b, List.of());
        };
    return settle(game, b, round, before, response);
  }

  // ---- night ----------------------------------------------------------------------------------

  /** A night confirmation; the night resolves when the last required one is in. */
  private PlayResponse confirmNight(GameSteps.Board b, GamePlayer sender, List<Action> actions) {
    if (actions.isEmpty()) throw new InvalidActionException("Send your night action");
    if (actions.stream().anyMatch(a -> a.type() == ActionType.SLEEP)) {
      confirmSleep(b, sender, actions);
    } else if (actions.stream().anyMatch(a -> PACK_ATTACKS.contains(a.type()))) {
      confirmPack(b, sender, actions);
    } else {
      confirmOwn(b, sender, actions);
    }
    if (!nightComplete(b)) return steps.waiting(b);
    return steps.night(b, nightActions(b), true);
  }

  /**
   * The sender's own actions, definitive: one or more (a role with several targets sends one action per target). A second
   * confirmation in the same night is a conflict (rules.md MASTER_FREE B). A wrong count is a 400 and saves nothing.
   */
  private void confirmOwn(GameSteps.Board b, GamePlayer sender, List<Action> actions) {
    if (actions.isEmpty() || actions.stream().anyMatch(a -> a.actor() != sender.getSeat())) {
      throw new InvalidActionException("Send one night action, and it must be yours");
    }
    if (confirmed(b, sender)) throw new ConflictException("You already confirmed your night action");
    actions.forEach(a -> NightResolver.checkAction(b.table(), a));
    NightResolver.checkCount(b.table(), actions);
    actions.forEach(a -> save(b, sender, a));
  }

  /** A seat without night power confirms he slept (rules.md 12, MASTER_FREE: every living seat confirms every night). */
  private void confirmSleep(GameSteps.Board b, GamePlayer sender, List<Action> actions) {
    Table table = b.table();
    if (actions.size() != 1 || actions.get(0).actor() != sender.getSeat() || actions.get(0).target() != null) {
      throw new InvalidActionException("Send only your own sleep");
    }
    if (!sleeps(table, table.seat(sender.getSeat()))) {
      throw new InvalidActionException("Only a living player without a night power can sleep (a pack member only if the pack cannot attack)");
    }
    if (confirmed(b, sender)) throw new ConflictException("You already confirmed your night action");
    save(b, sender, actions.get(0));
  }

  /**
   * The pack's attack from a living member. Whole-pack attack (attackerDecides false): every member sends the same victim,
   * the actor is replaced by the collective one, and he may change his mind. Attacker decides: only the wolf that attacks
   * confirms; the others only draft. The attacker may replace his own attack while the night is open.
   */
  private void confirmPack(GameSteps.Board b, GamePlayer sender, List<Action> sent) {
    Table table = b.table();
    Seat me = table.seat(sender.getSeat());
    if (!me.alive() || !table.inPack(me)) {
      throw new InvalidActionException("Only a living pack member can confirm the pack's attack");
    }
    if (sent.stream().anyMatch(a -> !PACK_ATTACKS.contains(a.type()))) {
      throw new InvalidActionException("The pack's attack cannot be mixed with other actions");
    }
    boolean decides = attackerDecides(b.game(), table);
    List<Action> actions = decides ? sent : GameSteps.collectiveActors(b, sent);
    if (decides) {
      // shortcut: the server does not check that the pack agreed on the attacker (the choice is only a live draft); store the choices if wolves abuse it
      if (actions.stream().anyMatch(a -> a.actor() != sender.getSeat())) {
        throw new InvalidActionException("Only the wolf that attacks can confirm the attack");
      }
      if (rows(b).stream().anyMatch(r -> PACK_ATTACKS.contains(r.getType()) && r.getSender().getSeat() != sender.getSeat())) {
        throw new ConflictException("Another wolf already confirmed the attack");
      }
    }
    actions.forEach(a -> NightResolver.checkAction(table, a));
    NightResolver.checkAtMostOneAttack(actions);
    pendingActions.deleteAll(rows(b).stream().filter(r -> r.getSender().getSeat() == sender.getSeat()).toList());
    actions.forEach(a -> save(b, sender, a));
  }

  /**
   * True unless the whole pack attacks (rules.md MASTER_FREE B): the deck is collective, more than one living seat may
   * attack tonight, and none of them has an explore or a rage. Then every member agrees on the victim.
   */
  private static boolean attackerDecides(Game game, Table table) {
    if (!GameSteps.collectiveMaul(game)) return true;
    List<Set<ActionType>> attacks =
        table.alive().stream()
            .map(s -> Roles.of(s.role()).nightActions(table, s))
            .filter(actions -> actions.stream().anyMatch(PACK_ATTACKS::contains))
            .toList();
    boolean alternatives = attacks.stream().anyMatch(a -> a.contains(ActionType.EXPLORE) || a.contains(ActionType.RAGE));
    return attacks.size() <= 1 || alternatives;
  }

  /** Every living seat outside the pack has confirmed (its action, or SLEEP), and the pack agrees (if it can attack). */
  private boolean nightComplete(GameSteps.Board b) {
    Table table = b.table();
    List<PendingAction> rows = rows(b);
    boolean ownDone =
        table.alive().stream()
            .filter(s -> !table.inPack(s) || !NightResolver.packMayAttack(table))
            .allMatch(s -> rows.stream().anyMatch(r -> r.getSender().getSeat() == s.seat()));
    return ownDone && packAgreed(b.game(), table, rows);
  }

  /**
   * True if the pack has nothing to agree on. Attacker decides: one confirmed attack is enough. Whole pack: every living
   * member sent the same attack (rules.md MASTER_FREE B).
   */
  private static boolean packAgreed(Game game, Table table, List<PendingAction> rows) {
    if (!NightResolver.packMayAttack(table)) return true;
    if (attackerDecides(game, table)) return rows.stream().anyMatch(r -> isPackAttack(table, r));
    List<Set<String>> shapes = table.alive().stream().filter(table::inPack).map(s -> shapeOf(rows, s.seat())).toList();
    return !shapes.isEmpty() && shapes.stream().allMatch(shape -> !shape.isEmpty() && shape.equals(shapes.get(0)));
  }

  /** The attack one seat sent, as a comparable set: kind, attacker and victim of each row. */
  private static Set<String> shapeOf(List<PendingAction> rows, int seat) {
    return rows.stream()
        .filter(r -> r.getSender().getSeat() == seat)
        .map(r -> r.getType() + ":" + r.getActor().getSeat() + ":" + (r.getTarget() == null ? "-" : r.getTarget().getSeat()))
        .collect(Collectors.toSet());
  }

  /** The night as confirmed: the own actions, and the pack's attack once the pack agrees (none otherwise). */
  private List<Action> nightActions(GameSteps.Board b) {
    Table table = b.table();
    List<PendingAction> rows = rows(b);
    List<Action> actions = new ArrayList<>();
    rows.stream()
        .filter(r -> r.getType() != ActionType.SLEEP && !isPackAttack(table, r))
        .map(MasterFreeService::toAction)
        .forEach(actions::add);
    List<PendingAction> packRows = rows.stream().filter(r -> isPackAttack(table, r)).toList();
    if (!packRows.isEmpty() && packAgreed(b.game(), table, rows)) {
      // once agreed every living member holds the same attack: the rows of one of them are the attack
      int agreed = packRows.get(0).getSender().getSeat();
      packRows.stream()
          .filter(r -> r.getSender().getSeat() == agreed)
          .map(MasterFreeService::toAction)
          .forEach(actions::add);
    }
    return actions;
  }

  // ---- day ------------------------------------------------------------------------------------

  /** A vote or a plague report, never both: the request says which one. */
  private PlayResponse confirmDay(GameSteps.Board b, GameSubPhase step, GamePlayer sender, PlayRequest request) {
    boolean votes = request.votes() != null && !request.votes().isEmpty();
    boolean actions = request.actions() != null && !request.actions().isEmpty();
    if (votes == actions) throw new InvalidActionException("Send either one vote or one plague report");
    if (votes) return confirmVote(b, step, sender, GameSteps.votes(b, request.votes()));
    return confirmReport(b, step, sender, GameSteps.actions(b, request.actions()));
  }

  /** One vote, from the sender himself; when every voter has voted the step resolves (rule 51: the stake is instant). */
  private PlayResponse confirmVote(GameSteps.Board b, GameSubPhase step, GamePlayer sender, List<Vote> votes) {
    Table table = b.table();
    List<Integer> candidates = steps.candidates(b, step);
    if (votes.size() != 1 || votes.get(0).voter() != sender.getSeat()) {
      throw new InvalidActionException("Send only your own vote");
    }
    Vote vote = votes.get(0);
    if (!DayResolver.voters(table, step, candidates).contains(vote.voter())) {
      throw new InvalidActionException("You cannot vote in this step");
    }
    if (!DayResolver.targets(table, step, candidates).contains(vote.target()) || vote.target() == vote.voter()) {
      throw new InvalidActionException("You cannot vote for that player");
    }
    if (rows(b).stream().anyMatch(r -> r.getSender().getSeat() == sender.getSeat() && r.getType() == ActionType.VOTE)) {
      throw new ConflictException("You already voted");
    }
    save(b, sender, new Action(vote.voter(), ActionType.VOTE, vote.target()));
    List<Integer> voters = DayResolver.voters(table, step, candidates);
    if (!everyoneVoted(b, voters)) return steps.waiting(b);
    return steps.vote(b, step, castVotesOf(b, voters));
  }

  /**
   * A plague report (rules.md D): from a living player, on an anointed one. More than half of the living
   * players reporting the same anointed = he dies, and the spreader's plague is applied as the master's would.
   */
  private PlayResponse confirmReport(GameSteps.Board b, GameSubPhase step, GamePlayer sender, List<Action> actions) {
    if (actions.size() != 1 || actions.get(0).type() != ActionType.PLAGUE || actions.get(0).actor() != sender.getSeat()) {
      throw new InvalidActionException("Send one plague report, from yourself");
    }
    Action report = actions.get(0);
    Table table = b.table();
    if (!table.seat(sender.getSeat()).alive()) throw new InvalidActionException("A dead player cannot report");
    if (!DayResolver.anointedToday(table).contains(report.target())) {
      throw new InvalidActionException("That player is not anointed today");
    }
    if (report.target() == sender.getSeat()) throw new InvalidActionException("The anointed cannot report himself");
    if (reports(rows(b), report.target()).stream().anyMatch(r -> r.getSender().getSeat() == sender.getSeat())) {
      throw new ConflictException("You already reported this player");
    }
    save(b, sender, report);
    List<PendingAction> reports = reports(rows(b), report.target());
    long alive = reports.stream().filter(r -> table.seat(r.getSender().getSeat()).alive()).count();
    if (alive > table.alive().size() / 2) return spread(b, step, report.target());
    return steps.waiting(b);
  }

  /** The plague applied with the spreader as actor (the master's step), and the reports on that player removed. */
  private PlayResponse spread(GameSteps.Board b, GameSubPhase step, int target) {
    int spreader =
        b.table().seats().stream()
            .filter(s -> s.role() == Role.PLAGUE_SPREADER)
            .findFirst()
            .orElseThrow(() -> new InvalidActionException("There is no plague spreader in this game"))
            .seat();
    pendingActions.deleteAll(reports(rows(b), target));
    List<Action> plague = List.of(new Action(spreader, ActionType.PLAGUE, target));
    if (step == GameSubPhase.EXTRA) return steps.plagueAfterStake(b, plague);
    int round = b.game().getRound();
    PlayResponse response = steps.dayPlague(b, step, plague);
    return GameTimer.moved(b.game(), round, step) ? response : voteAfterDeath(b, step, response);
  }

  /**
   * The same vote goes on after a plague death: who voted for the dead must vote again, so those votes are removed. If
   * the dead was the last missing voter of a ballot, the votes are counted now: no other vote would come to do it.
   */
  private PlayResponse voteAfterDeath(GameSteps.Board b, GameSubPhase step, PlayResponse plague) {
    Table table = b.table();
    pendingActions.deleteAll(
        rows(b).stream().filter(r -> r.getType() == ActionType.VOTE && !table.seat(r.getTarget().getSeat()).alive()).toList());
    List<Integer> voters = DayResolver.voters(table, step, steps.candidates(b, step));
    if (!everyoneVoted(b, voters)) return plague;
    PlayResponse counted = steps.vote(b, step, castVotesOf(b, voters));
    List<String> deaths = new ArrayList<>(plague.deaths());
    deaths.addAll(counted.deaths());
    return new PlayResponse(
        counted.round(), counted.phase(), counted.subphase(), deaths, counted.eliminated(), counted.candidates(),
        counted.insights(), counted.toldBlocked(), counted.winner());
  }

  /** The votes of the step: the cast ones, and a random valid one for each voter who did not vote (rules.md MASTER_FREE C). */
  private List<Vote> votesWithRandom(GameSteps.Board b, GameSubPhase step) {
    Table table = b.table();
    List<Integer> candidates = steps.candidates(b, step);
    List<Integer> voters = DayResolver.voters(table, step, candidates);
    List<Vote> result = new ArrayList<>(castVotesOf(b, voters));
    List<Integer> voted = result.stream().map(Vote::voter).toList();
    for (int voter : voters) {
      if (voted.contains(voter)) continue;
      List<Integer> valid = DayResolver.targets(table, step, candidates).stream().filter(t -> t != voter).toList();
      result.add(new Vote(voter, steps.pick(valid)));
    }
    return result;
  }

  // ---- after the stake ------------------------------------------------------------------------

  /** EXTRA: a plague report (the living may report while a dead Sam waits) or Sam's revenge, never both at once. */
  private PlayResponse confirmExtra(GameSteps.Board b, GamePlayer sender, List<Action> actions) {
    if (actions.stream().noneMatch(a -> a.type() == ActionType.PLAGUE)) return confirmRevenge(b, sender, actions);
    if (actions.stream().anyMatch(a -> a.type() != ActionType.PLAGUE)) {
      throw new InvalidActionException("Send the plague report and the revenge in separate requests");
    }
    return confirmReport(b, GameSubPhase.EXTRA, sender, actions);
  }

  /** Sam's revenge, from the voted player himself; an empty request means no revenge (rules.md 54). */
  private PlayResponse confirmRevenge(GameSteps.Board b, GamePlayer sender, List<Action> actions) {
    Integer eliminated = b.game().getEliminatedSeat();
    if (eliminated == null || sender.getSeat() != eliminated) {
      throw new InvalidActionException("Only the player voted out can take revenge now");
    }
    return steps.closeDay(b, actions);
  }

  // ---- settle ---------------------------------------------------------------------------------

  /**
   * After a step: the day closes at once unless a dead Sam must take revenge (rules.md 9, 51); the
   * confirmations of a subphase that ended are removed; the timer restarts; no private answer leaves.
   */
  private PlayResponse settle(Game game, GameSteps.Board b, int round, GameSubPhase before, PlayResponse response) {
    PlayResponse answer = closeIfNoRevenge(game, b, response);
    if (GameTimer.moved(game, round, before)) {
      pendingActions.deleteByGame(game);
    }
    GameTimer.restartIfMoved(game, round, before);
    return withoutPrivate(answer);
  }

  /** After the stake, unless a dead Sam must take revenge, the day closes now and the next night starts. */
  private PlayResponse closeIfNoRevenge(Game game, GameSteps.Board b, PlayResponse response) {
    if (game.getSubphase() != GameSubPhase.EXTRA || game.getEndedAt() != null) return response;
    GameSteps.Board fresh = steps.reload(b);
    Seat eliminated = fresh.table().seat(game.getEliminatedSeat());
    boolean samWaits = eliminated.role() == Role.SAM && !eliminated.alive();
    return samWaits ? response : steps.closeDay(fresh, List.of());
  }

  /** MASTER_FREE answers carry no private answers (insights, toldBlocked): they are read with GET /game/insights (rules.md 12, A). */
  private static PlayResponse withoutPrivate(PlayResponse r) {
    return new PlayResponse(
        r.round(), r.phase(), r.subphase(), r.deaths(), r.eliminated(), r.candidates(), List.of(), List.of(), r.winner());
  }

  // ---- helpers --------------------------------------------------------------------------------

  /** The confirmations of the running subphase. */
  private List<PendingAction> rows(GameSteps.Board b) {
    return pendingActions.findByGameAndRoundAndSubphase(b.game(), b.game().getRound(), b.game().getSubphase());
  }

  /** The votes cast in this step, as engine votes. */
  private List<Vote> castVotes(GameSteps.Board b) {
    return rows(b).stream()
        .filter(r -> r.getType() == ActionType.VOTE)
        .map(r -> new Vote(r.getSender().getSeat(), r.getTarget().getSeat()))
        .toList();
  }

  /** The votes cast by these voters only (a voter who died in a ballot does not count). */
  private List<Vote> castVotesOf(GameSteps.Board b, List<Integer> voters) {
    return castVotes(b).stream().filter(v -> voters.contains(v.voter())).toList();
  }

  /** True when every one of these voters has a vote in this step. */
  private boolean everyoneVoted(GameSteps.Board b, List<Integer> voters) {
    return castVotes(b).stream().map(Vote::voter).toList().containsAll(voters);
  }

  /** The plague reports on one anointed player. */
  private static List<PendingAction> reports(List<PendingAction> rows, int target) {
    return rows.stream().filter(r -> r.getType() == ActionType.PLAGUE && r.getTarget().getSeat() == target).toList();
  }

  private static Action toAction(PendingAction row) {
    return new Action(row.getActor().getSeat(), row.getType(), row.getTarget() == null ? null : row.getTarget().getSeat());
  }

  /** True if this seat has confirmed the running night (its action, or SLEEP). */
  private boolean confirmed(GameSteps.Board b, GamePlayer sender) {
    return rows(b).stream().anyMatch(r -> r.getSender().getSeat() == sender.getSeat());
  }

  /** The seats the running step waits for: every living one at night, the voters in a vote, none in EXTRA. */
  private List<Integer> expectedSeats(GameSteps.Board b, Table table, GameSubPhase step) {
    return switch (step) {
      case NIGHT -> table.alive().stream().map(Seat::seat).toList();
      case VOTE, BALLOT_1, BALLOT_2 -> DayResolver.voters(table, step, steps.candidates(b, step));
      case EXTRA -> List.of();
    };
  }

  /** True if this seat has confirmed the step. When one wolf decides, his attack counts for the whole pack: the mates never confirm. */
  private static boolean hasConfirmed(Game game, Table table, List<PendingAction> rows, GameSubPhase step, int seat) {
    if (step != GameSubPhase.NIGHT) {
      return rows.stream().anyMatch(r -> r.getType() == ActionType.VOTE && r.getSender().getSeat() == seat);
    }
    boolean packDecided =
        table.inPack(table.seat(seat)) && NightResolver.packMayAttack(table) && attackerDecides(game, table);
    return packDecided ? packAgreed(game, table, rows) : rows.stream().anyMatch(r -> r.getSender().getSeat() == seat);
  }

  /** True if this seat is alive, has no night action, and is outside the pack or the pack cannot attack tonight. */
  private static boolean sleeps(Table table, Seat seat) {
    boolean packQuiet = !table.inPack(seat) || !NightResolver.packMayAttack(table);
    return seat.alive() && packQuiet && Roles.of(seat.role()).nightActions(table, seat).isEmpty();
  }

  /** True if the row is a pack member's attack (the pack confirms it together). */
  private static boolean isPackAttack(Table table, PendingAction row) {
    return packMember(table, row.getSender()) && PACK_ATTACKS.contains(row.getType());
  }

  /** True if this player is in the pack now (the dorky counts once he joined). */
  private static boolean packMember(Table table, GamePlayer player) {
    return table.inPack(table.seat(player.getSeat()));
  }

  /** Saves one confirmation of the sender. */
  private void save(GameSteps.Board b, GamePlayer sender, Action action) {
    pendingActions.save(
        PendingAction.builder()
            .game(b.game())
            .round(b.game().getRound())
            .subphase(b.game().getSubphase())
            .sender(sender)
            .type(action.type())
            .actor(b.bySeat().get(action.actor()))
            .target(action.target() == null ? null : b.bySeat().get(action.target()))
            .build());
  }

  private static PendingResponse pendingResponse(GameSteps.Board b, PendingAction row) {
    String target = row.getTarget() == null ? null : b.name(row.getTarget().getSeat());
    return new PendingResponse(b.name(row.getSender().getSeat()), row.getType(), b.name(row.getActor().getSeat()), target);
  }

  /**
   * The reports per anointed player, and how many make a majority of the living now. A night PLAGUE is the spreader's
   * anointing, not a report. Only living reporters count, as in confirmReport: a dead reporter's report is dropped.
   */
  private static List<PlagueReportResponse> plagueReports(GameSteps.Board b, List<PendingAction> rows, Table table) {
    int needed = table.alive().size() / 2 + 1;
    return rows.stream()
        .filter(r -> r.getType() == ActionType.PLAGUE && r.getSubphase() != GameSubPhase.NIGHT)
        .filter(r -> table.seat(r.getSender().getSeat()).alive())
        .collect(Collectors.groupingBy(r -> r.getTarget().getSeat(), TreeMap::new, Collectors.counting()))
        .entrySet()
        .stream()
        .map(e -> new PlagueReportResponse(b.name(e.getKey()), e.getValue().intValue(), needed))
        .toList();
  }

  /** In MASTER_FREE any living player may report, but nobody reports himself: his seat is no target. */
  private static ActionOption anyLivingReports(ActionOption option, Table table, Seat mine) {
    List<Integer> living = table.alive().stream().map(Seat::seat).toList();
    List<Integer> targets = option.targets().stream().filter(t -> t != mine.seat()).toList();
    return new ActionOption(ActionType.PLAGUE, living, targets, false);
  }

  /** Shown to a seat that may send it, and the pack's attacks to every living pack member. */
  private static boolean offeredTo(ActionOption option, Table table, Seat mine) {
    boolean pack = PACK_ATTACKS.contains(option.type()) && mine.alive() && table.inPack(mine);
    return pack || option.actors().contains(mine.seat());
  }
}
