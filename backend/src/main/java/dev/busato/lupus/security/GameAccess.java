package dev.busato.lupus.security;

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

  /**
   * True if the caller is the master of the game. A game that does not exist is answered with true on
   * purpose: the service then gives 404, instead of a misleading 403 for every caller.
   */
  @Transactional(readOnly = true)
  public boolean isMaster(String publicId, PlayerPrincipal me) {
    return gameRepository
        .findByPublicId(publicId)
        .map(game -> game.getMaster().getId().equals(me.id()))
        .orElse(true);
  }
}
