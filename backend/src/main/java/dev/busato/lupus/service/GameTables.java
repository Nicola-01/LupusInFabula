package dev.busato.lupus.service;

import dev.busato.lupus.engine.PastAction;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GamePlayer;
import java.util.Collection;
import java.util.List;

/**
 * Builds the engine's {@link Table} from the entities. Shared by the play steps and the role views, so
 * both see the same seats, deaths and history.
 */
final class GameTables {

  private GameTables() {}

  /** The table now: the deaths written on the seats are already visible, the log is in insertion order. */
  static Table of(Game game, Collection<GamePlayer> seats, List<GameAction> log) {
    List<Seat> engineSeats =
        seats.stream()
            .map(gp -> new Seat(gp.getSeat(), gp.getPlayer().getId(), gp.getRole(), gp.getDeathRound() == null, gp.getDeathRound()))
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
                a.isBlocked()))
            .toList();
    return new Table(game.getRound(), engineSeats, history, game.getSettings());
  }
}
