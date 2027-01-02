package dev.busato.lupus.service;

import dev.busato.lupus.engine.PastAction;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.exceptions.GameNotFoundException;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.RoleType;
import dev.busato.lupus.repository.GameRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Builds the engine's {@link Table} from the entities. Shared by the play steps and the role views, so
 * both see the same seats, deaths and history.
 */
final class GameTables {

  private GameTables() {}

  /** The game with this public id; 404 if missing. Who may act on it is checked by the callers. */
  static Game find(GameRepository gameRepository, String publicId) {
    return gameRepository.findByPublicId(publicId).orElseThrow(() -> new GameNotFoundException(publicId));
  }

  /**
   * The game for a write: its row stays locked until the transaction ends, so the concurrent writes of the same
   * game run one after the other. Must be the first read of the game in the transaction.
   */
  static Game findForUpdate(GameRepository gameRepository, String publicId) {
    return gameRepository.findByPublicIdForUpdate(publicId).orElseThrow(() -> new GameNotFoundException(publicId));
  }

  /** True if no master plays: the players send their own actions (rules.md MASTER_FREE). */
  static boolean isMasterFree(Game game) {
    return game.getSettings().contains(GameSetting.MASTER_FREE);
  }

  /** The table now: the deaths written on the seats are already visible, the log is in insertion order. */
  static Table of(Game game, Collection<GamePlayer> seats, List<GameAction> log) {
    List<Seat> engineSeats =
        seats.stream()
            .map(gp -> new Seat(gp.getSeat(), gp.getPlayer().getId(), gp.getRole(), gp.getDeathRound() == null, gp.getDeathRound(), gp.getDeathSubphase()))
            .toList();
    List<PastAction> history =
        log.stream()
            .map(a -> new PastAction(
                a.getRound(),
                a.getPhase(),
                a.getSubphase(),
                a.getActor().getSeat(),
                a.getType(),
                a.getTarget() == null ? null : a.getTarget().getSeat(),
                a.isBlocked(),
                a.getLandedOn() == null ? null : a.getLandedOn().getSeat(),
                a.getOutcome()))
            .toList();
    return new Table(game.getRound(), engineSeats, history, game.getSettings(), hangmanTarget(game, engineSeats));
  }

  /**
   * The seat the hangman must see burnt: one of the GOOD seats, chosen by the hash of the game id (as the judas wolf).
   * Null if there is no hangman, no GOOD seat, or no game id yet.
   */
  static Integer hangmanTarget(Game game, List<Seat> seats) {
    if (game.getId() == null || seats.stream().noneMatch(s -> s.role() == Role.HANGMAN)) return null;
    List<Seat> good = seats.stream()
        .filter(s -> s.role().getType() == RoleType.GOOD)
        .sorted(Comparator.comparingInt(Seat::seat))
        .toList();
    if (good.isEmpty()) return null;
    return good.get(Math.floorMod(game.getId().hashCode(), good.size())).seat();
  }
}
