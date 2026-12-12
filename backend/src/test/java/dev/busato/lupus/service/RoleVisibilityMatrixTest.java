package dev.busato.lupus.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.busato.lupus.engine.PastAction;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Player;
import dev.busato.lupus.model.Role;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Checks the whole visibility matrix of a 12-seat table against the rules, pair by pair. Pure unit
 * test: no database, the table is built by hand.
 */
class RoleVisibilityMatrixTest {

  /** One role per seat: seat n has ROLES.get(n - 1). */
  private static final List<Role> ROLES =
      List.of(
          Role.WOLF,
          Role.BERSERKER,
          Role.EXPLORER,
          Role.PUPPY,
          Role.DORKY,
          Role.GIUDA,
          Role.ILLUSIONIST,
          Role.MASON,
          Role.MASON,
          Role.SEER,
          Role.FARMER,
          Role.HAMSTER);

  private record Setup(Game game, List<GamePlayer> players, Table table) {}

  private final Player master = Player.builder().id(UUID.randomUUID()).username("master").build();

  private Game game(GameSetting... settings) {
    EnumSet<GameSetting> set = EnumSet.noneOf(GameSetting.class);
    set.addAll(List.of(settings));
    return Game.builder().id(UUID.randomUUID()).master(master).settings(set).build();
  }

  private GamePlayer seat(Game game, Role role, int seat) {
    Player player = Player.builder().id(UUID.randomUUID()).username("p" + seat).build();
    return seatOf(game, player, role, seat);
  }

  private static GamePlayer seatOf(Game game, Player player, Role role, int seat) {
    return GamePlayer.builder()
        .id(UUID.randomUUID())
        .game(game)
        .player(player)
        .role(role)
        .seat(seat)
        .build();
  }

  /** The engine table of the given seats (alive unless the test sets a death round), with the history. */
  private static Table table(Game game, List<GamePlayer> seats, PastAction... history) {
    List<Seat> engine =
        seats.stream()
            .map(gp -> new Seat(gp.getSeat(), gp.getPlayer().getId(), gp.getRole(), gp.getDeathRound() == null, gp.getDeathRound()))
            .toList();
    return new Table(1, engine, List.of(history), game.getSettings());
  }

  private static PastAction point(int actor, int target) {
    return new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, ActionType.POINT, target, false);
  }

  /** The 12 seats of ROLES; {@code deadSeat} (0 = nobody) is dead since round 1. */
  private Setup setup(Game game, int deadSeat, PastAction... history) {
    List<GamePlayer> players = new ArrayList<>();
    for (int i = 0; i < ROLES.size(); i++) players.add(seat(game, ROLES.get(i), i + 1));
    if (deadSeat > 0) players.get(deadSeat - 1).setDeathRound(1);
    return new Setup(game, players, table(game, players, history));
  }

  /** A wolf-aware seat: the core pack and the puppy always, the dorky once he joined. */
  private static boolean wolfAware(Role role, boolean dorkyJoined) {
    return switch (role) {
      case WOLF, BERSERKER, EXPLORER, PUPPY -> true;
      case DORKY -> dorkyJoined;
      default -> false;
    };
  }

  /** The rules, written once more: does the viewer see the target's role? Viewer is never GIUDA. */
  private static boolean expected(Role viewer, Role target, boolean dorkyJoined, boolean wolvesKnowDorky) {
    if (wolfAware(viewer, dorkyJoined) && wolfAware(target, dorkyJoined)) return true;
    if (wolvesKnowDorky && wolfAware(viewer, dorkyJoined) && target == Role.DORKY) return true;
    return viewer == Role.MASON && target == Role.MASON;
  }

  /** Checks one viewer against every other seat. */
  private void assertRow(Setup s, GamePlayer viewer, boolean dorkyJoined, boolean wolvesKnowDorky) {
    for (GamePlayer target : s.players()) {
      if (target.getSeat() == viewer.getSeat()) continue;
      assertEquals(
          expected(viewer.getRole(), target.getRole(), dorkyJoined, wolvesKnowDorky),
          RoleVisibility.canSee(s.game(), s.table(), viewer, target),
          viewer.getRole() + " (seat " + viewer.getSeat() + ") -> " + target.getRole() + " (seat " + target.getSeat() + ")");
    }
  }

  /** Checks every viewer of the table, except giuda who is covered by his own tests. */
  private void assertMatrix(Setup s, boolean dorkyJoined, boolean wolvesKnowDorky) {
    for (GamePlayer viewer : s.players()) {
      if (viewer.getRole() == Role.GIUDA) continue;
      assertRow(s, viewer, dorkyJoined, wolvesKnowDorky);
    }
  }

  @Test
  void matrixWithoutSettings() {
    assertMatrix(setup(game(), 0), false, false);
  }

  @Test
  void matrixWithWolvesKnowDorky() {
    assertMatrix(setup(game(GameSetting.WOLVES_KNOW_DORKY), 0), false, true);
  }

  @Test
  void matrixWithJoinedDorky() {
    // the dorky (seat 5) pointed at the wolf (seat 1)
    assertMatrix(setup(game(), 0, point(5, 1)), true, false);
  }

  @Test
  void matrixWithDeadViewers() {
    // rule 50: each viewer, alone dead, sees what he would see alive
    for (int deadSeat = 1; deadSeat <= ROLES.size(); deadSeat++) {
      Role role = ROLES.get(deadSeat - 1);
      if (role == Role.GIUDA) continue;
      Setup s = setup(game(), deadSeat);
      assertRow(s, s.players().get(deadSeat - 1), false, false);
    }
  }

  @Test
  void masterFreeMasterFollowsTheMatrix() {
    Game game = game(GameSetting.MASTER_FREE);
    List<GamePlayer> players = new ArrayList<>();
    for (int i = 0; i < ROLES.size(); i++) {
      // seat 11 (FARMER) is the master's seat
      players.add(i == 10 ? seatOf(game, master, ROLES.get(i), i + 1) : seat(game, ROLES.get(i), i + 1));
    }
    Table table = table(game, players);
    GamePlayer masterSeat = players.get(10);

    assertFalse(RoleVisibility.seesAll(game, master.getId()));
    assertFalse(RoleVisibility.canSee(game, table, masterSeat, players.get(0)));
    assertTrue(RoleVisibility.canSee(game, table, masterSeat, masterSeat));
  }

  @Test
  void endedGameSeesAll() {
    for (Game game : List.of(game(), game(GameSetting.MASTER_FREE))) {
      game.setEndedAt(Instant.now());
      assertTrue(RoleVisibility.seesAll(game, UUID.randomUUID()));
      assertTrue(RoleVisibility.seesAll(game, master.getId()));
    }
  }

  @Test
  void spectatorSeesNothing() {
    Setup s = setup(game(), 0);
    for (GamePlayer target : s.players()) {
      assertFalse(RoleVisibility.canSee(s.game(), s.table(), null, target));
    }
  }

  @Test
  void giudaSeesOnlyHisWolf() {
    for (int i = 0; i < 5; i++) {
      Setup s = setup(game(), 0);
      GamePlayer giuda = s.players().get(5);
      Seat judas = RoleVisibility.judasWolf(s.game(), s.table()).orElseThrow();
      assertTrue(List.of(1, 2, 3).contains(judas.seat()), "judas wolf must be from the core pack");

      List<Integer> seen = new ArrayList<>();
      for (GamePlayer target : s.players()) {
        if (target.getSeat() != giuda.getSeat() && RoleVisibility.canSee(s.game(), s.table(), giuda, target)) {
          seen.add(target.getSeat());
        }
      }
      assertEquals(List.of(judas.seat()), seen);
    }
  }

  @Test
  void giudaKeepsHisDeadWolf() {
    Game game = game();
    Setup s = setup(game, 0);
    int judasSeat = RoleVisibility.judasWolf(game, s.table()).orElseThrow().seat();
    s.players().get(judasSeat - 1).setDeathRound(1);
    Table table = table(game, s.players());
    GamePlayer giuda = s.players().get(5);

    assertFalse(table.seat(judasSeat).alive());
    assertEquals(judasSeat, RoleVisibility.judasWolf(game, table).orElseThrow().seat());
    List<Integer> seen = new ArrayList<>();
    for (GamePlayer target : s.players()) {
      if (target.getSeat() != giuda.getSeat() && RoleVisibility.canSee(game, table, giuda, target)) {
        seen.add(target.getSeat());
      }
    }
    assertEquals(List.of(judasSeat), seen);
  }
}
