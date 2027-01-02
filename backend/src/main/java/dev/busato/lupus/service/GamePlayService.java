package dev.busato.lupus.service;

import dev.busato.lupus.dto.ActionOptionResponse;
import dev.busato.lupus.dto.ActionsResponse;
import dev.busato.lupus.dto.PlayRequest;
import dev.busato.lupus.dto.PlayResponse;
import dev.busato.lupus.engine.ActionOptions;
import dev.busato.lupus.exceptions.GameEndedException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.repository.GameRepository;
import dev.busato.lupus.security.PlayerPrincipal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The play of a game. With a master, the master sends each step ({@link GameSteps}); in MASTER_FREE the
 * players send their own confirmations ({@link MasterFreeService}). Every play publishes a
 * {@link GameUpdatedEvent}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GamePlayService {

  private final GameRepository gameRepository;
  private final GameSteps steps;
  private final MasterFreeService masterFree;
  private final ApplicationEventPublisher events;

  /** Plays the current subphase with the request of the caller (the master, or a seated player in MASTER_FREE). */
  @Transactional
  public PlayResponse play(String publicId, PlayRequest request, PlayerPrincipal me) {
    Game game = GameTables.findForUpdate(gameRepository, publicId);
    if (game.getEndedAt() != null) throw new GameEndedException();
    PlayResponse response =
        GameTables.isMasterFree(game) ? masterFree.play(game, request, me.id()) : masterPlay(game, request);
    events.publishEvent(new GameUpdatedEvent(publicId));
    return response;
  }

  /** The master's play: the step of the subphase, with the actions or votes of the request. */
  private PlayResponse masterPlay(Game game, PlayRequest request) {
    GameSubPhase before = game.getSubphase();
    int round = game.getRound();
    PlayResponse response = steps.step(steps.board(game), before, request);
    GameTimer.restartIfMoved(game, round, before);
    log.info("Game {}: {} -> {}", game.getPublicId(), before, game.getSubphase());
    return response;
  }

  /**
   * What can be sent now, with the targets the engine accepts (same validation as play). An ended game has
   * nothing to send: an empty list instead of 409.
   */
  @Transactional(readOnly = true)
  public ActionsResponse options(String publicId, PlayerPrincipal me) {
    Game game = GameTables.find(gameRepository, publicId);
    return GameTables.isMasterFree(game) ? masterFree.options(game, me.id()) : masterOptions(game);
  }

  private ActionsResponse masterOptions(Game game) {
    if (game.getEndedAt() != null) {
      return new ActionsResponse(game.getRound(), game.getPhase(), game.getSubphase(), List.of(), List.of(), List.of(), List.of(), 0, 0);
    }
    GameSteps.Board b = steps.board(game);
    GameSubPhase subphase = game.getSubphase();
    List<Integer> candidates = steps.candidates(b, subphase);
    boolean collective = GameSteps.collectiveMaul(game);
    List<ActionOptionResponse> options =
        ActionOptions.of(b.table(), subphase, game.getEliminatedSeat(), candidates).stream()
            .map(o -> new ActionOptionResponse(
                o.type(), GameSteps.names(b, o.actors()), GameSteps.names(b, o.targets()), o.required(), o.type() == ActionType.MAUL && collective, o.count()))
            .toList();
    return new ActionsResponse(game.getRound(), game.getPhase(), subphase, options, List.of(), List.of(), List.of(), 0, 0);
  }
}
