package dev.busato.lupus.service;

import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.util.Optional;
import java.util.UUID;

/** Who can see the role of whom in a game. Pure rules, no database: the table comes from the caller. */
final class RoleVisibility {

  private RoleVisibility() {}

  /**
   * Game over, or the master of a game that has one (not MASTER_FREE): sees every role. Uses the id
   * because the master has no seat. A null viewer (anonymous) sees only what canSee gives: nothing.
   */
  static boolean seesAll(Game game, UUID viewerId) {
    return game.getEndedAt() != null || runsGame(game, viewerId);
  }

  /**
   * The master of a game that has one (not MASTER_FREE): he runs it, so he sees everything. Uses the id
   * because the master has no seat. A null viewer (anonymous) is never the master.
   */
  private static boolean runsGame(Game game, UUID viewerId) {
    if (viewerId == null) return false;
    // in master-free the master is a normal player: his view comes from canSee
    return viewerId.equals(game.getMaster().getId())
        && !game.getSettings().contains(GameSetting.MASTER_FREE);
  }

  /**
   * Whose private answers (seer, medium, dorky, blocks) a viewer reads: the master of a game with a master reads
   * everybody's; everybody else, also after the end, only his own. A spectator (null viewer) reads none.
   */
  static boolean seesAnswersOf(Game game, UUID viewerId, UUID playerId) {
    return runsGame(game, viewerId) || (viewerId != null && viewerId.equals(playerId));
  }

  /**
   * A player's view, rule by rule (the first that applies). {@code viewer} null = doesn't play (spectator,
   * master without a seat): sees nothing. The table is built once by the caller from the log.
   */
  static boolean canSee(Game game, Table table, GamePlayer viewer, GamePlayer target) {
    if (viewer == null) return false;
    if (viewer.getId().equals(target.getId())) return true;

    Seat me = table.seat(viewer.getSeat());
    Seat them = table.seat(target.getSeat());
    return sharesPack(table, me, them)
        || seesDorky(game, table, me, them)
        || seesJudasWolf(game, table, me, them)
        || sharesMasons(me, them);
  }

  /** The wolves see each other: the pack (the puppy is always in it). */
  private static boolean sharesPack(Table table, Seat me, Seat them) {
    return wolfAware(table, me) && wolfAware(table, them);
  }

  /** True if the seat knows the wolves and is known by them: a pack member. */
  private static boolean wolfAware(Table table, Seat seat) {
    return table.inPack(seat);
  }

  /**
   * With WOLVES_KNOW_DORKY a wolf-aware seat sees the dorky's role even outside the pack. One direction
   * only: the dorky still does not see the wolves until he joins.
   */
  private static boolean seesDorky(Game game, Table table, Seat me, Seat them) {
    return game.getSettings().contains(GameSetting.WOLVES_KNOW_DORKY)
        && wolfAware(table, me)
        && them.role() == Role.DORKY;
  }

  /** A night action is seen by its actor and, if both are in the pack, by the rest of the pack. Null viewer: none. */
  static boolean seesNightAction(Table table, GamePlayer viewer, GamePlayer actor) {
    if (viewer == null) return false;
    if (viewer.getId().equals(actor.getId())) return true;
    return table.inPack(table.seat(viewer.getSeat())) && table.inPack(table.seat(actor.getSeat()));
  }

  /** Giuda sees only the one wolf chosen by {@link #judasWolf}. */
  private static boolean seesJudasWolf(Game game, Table table, Seat me, Seat them) {
    return me.role() == Role.GIUDA
        && judasWolf(game, table).map(wolf -> wolf.seat() == them.seat()).orElse(false);
  }

  private static boolean sharesMasons(Seat me, Seat them) {
    return me.role() == Role.MASON && them.role() == Role.MASON;
  }

  /**
   * The wolf giuda sees: the initial core pack (alive or dead, by seat), index = hash of the game id mod
   * its size. Empty if there is no core pack. Dead wolves count, so the choice never changes during the game.
   */
  static Optional<Seat> judasWolf(Game game, Table table) {
    var corePack = table.seats().stream().filter(s -> Table.CORE_PACK.contains(s.role())).toList();
    if (corePack.isEmpty()) return Optional.empty();
    return Optional.of(corePack.get(Math.floorMod(game.getId().hashCode(), corePack.size())));
  }
}
