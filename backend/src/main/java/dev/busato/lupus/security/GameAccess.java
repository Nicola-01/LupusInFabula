package dev.busato.lupus.security;

import dev.busato.lupus.model.GameCommand;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks on games for {@code @PreAuthorize("@gameAccess...")}. The bean name {@code gameAccess} is the one
 * used in the SpEL expression.
 */
@Component("gameAccess")
@RequiredArgsConstructor
public class GameAccess {

  private final GameRepository gameRepository;
  private final GamePlayerRepository gamePlayerRepository;

  /**
   * True if the caller is the master of the game. A game that does not exist is answered with true on
   * purpose: the service then gives 404, instead of a misleading 403 for every caller.
   */
  @Transactional(readOnly = true)
  public boolean isMaster(String publicId, PlayerPrincipal me) {
    return gameRepository
        .findByPublicId(publicId)
        .map(game -> isMaster(game, me))
        .orElse(true);
  }

  /**
   * Who may read the actions and send them: the master in a game with a master, any seated player in a
   * MASTER_FREE game (the dead too: they vote). Missing game = true, as in isMaster.
   */
  @Transactional(readOnly = true)
  public boolean canPlay(String publicId, PlayerPrincipal me) {
    return gameRepository
        .findByPublicId(publicId)
        .map(game -> game.getSettings().contains(GameSetting.MASTER_FREE)
            ? gamePlayerRepository.existsByGame_PublicIdAndPlayer_Id(publicId, me.id())
            : isMaster(game, me))
        .orElse(true);
  }

  /** TIMEOUT is for the seated players (MASTER_FREE); every other command is the master's. */
  @Transactional(readOnly = true)
  public boolean canCommand(String publicId, GameCommand command, PlayerPrincipal me) {
    return command == GameCommand.TIMEOUT ? canPlay(publicId, me) : isMaster(publicId, me);
  }

  private static boolean isMaster(dev.busato.lupus.model.Game game, PlayerPrincipal me) {
    return game.getMaster().getId().equals(me.id());
  }
}
