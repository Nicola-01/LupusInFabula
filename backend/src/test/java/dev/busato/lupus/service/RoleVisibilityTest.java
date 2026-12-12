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
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RoleVisibilityTest {

  private final Player master = Player.builder().id(UUID.randomUUID()).username("master").build();

  private Game game(GameSetting... settings) {
    EnumSet<GameSetting> set = EnumSet.noneOf(GameSetting.class);
    set.addAll(List.of(settings));
    return Game.builder().id(UUID.randomUUID()).master(master).settings(set).build();
  }

  private GamePlayer seat(Game game, Role role, int seat) {
    Player player = Player.builder().id(UUID.randomUUID()).username("p" + seat).build();
    return GamePlayer.builder()
        .id(UUID.randomUUID())
        .game(game)
        .player(player)
        .role(role)
        .seat(seat)
        .build();
  }

  /** The engine table of the given seats (alive unless the test sets a death round), with the history. */
  private Table table(Game game, List<GamePlayer> seats, PastAction... history) {
    List<Seat> engine =
        seats.stream()
            .map(gp -> new Seat(gp.getSeat(), gp.getPlayer().getId(), gp.getRole(), gp.getDeathRound() == null, gp.getDeathRound()))
            .toList();
    return new Table(1, engine, List.of(history), game.getSettings());
  }

  private static PastAction point(int actor, int target) {
    return new PastAction(1, GamePhase.NIGHT, GameSubPhase.NIGHT, actor, ActionType.POINT, target, false);
  }

  @Test
  void gameOverSeesEveryone() {
    Game game = game();
    game.setEndedAt(Instant.now());
    assertTrue(RoleVisibility.seesAll(game, UUID.randomUUID()));
  }

  @Test
  void masterSeesEveryone() {
    Game game = game();
    assertTrue(RoleVisibility.seesAll(game, master.getId()));
  }

  @Test
  void masterInMasterFreeSeesOnlyOwnSeat() {
    Game game = game(GameSetting.MASTER_FREE);
    GamePlayer masterSeat = seat(game, Role.FARMER, 1);
    GamePlayer other = seat(game, Role.SEER, 2);
    Table table = table(game, List.of(masterSeat, other));
    assertFalse(RoleVisibility.seesAll(game, master.getId()));
    assertTrue(RoleVisibility.canSee(game, table, masterSeat, masterSeat));
    assertFalse(RoleVisibility.canSee(game, table, masterSeat, other));
  }

  @Test
  void spectatorSeesNothing() {
    Game game = game();
    GamePlayer target = seat(game, Role.WOLF, 1);
    Table table = table(game, List.of(target));
    assertFalse(RoleVisibility.seesAll(game, UUID.randomUUID()));
    assertFalse(RoleVisibility.canSee(game, table, null, target));
  }

  @Test
  void playerSeesOwnRole() {
    Game game = game();
    GamePlayer viewer = seat(game, Role.SEER, 1);
    assertTrue(RoleVisibility.canSee(game, table(game, List.of(viewer)), viewer, viewer));
  }

  @Test
  void wolvesSeeEachOther() {
    Game game = game();
    GamePlayer wolf = seat(game, Role.WOLF, 1);
    GamePlayer berserker = seat(game, Role.BERSERKER, 2);
    Table table = table(game, List.of(wolf, berserker));
    assertTrue(RoleVisibility.canSee(game, table, wolf, berserker));
    assertTrue(RoleVisibility.canSee(game, table, berserker, wolf));
  }

  @Test
  void wolfAndPuppySeeEachOther() {
    Game game = game();
    GamePlayer wolf = seat(game, Role.WOLF, 1);
    GamePlayer puppy = seat(game, Role.PUPPY, 2);
    Table table = table(game, List.of(wolf, puppy));
    assertTrue(RoleVisibility.canSee(game, table, wolf, puppy));
    assertTrue(RoleVisibility.canSee(game, table, puppy, wolf));
  }

  @Test
  void wolfDoesNotSeeSeer() {
    Game game = game();
    GamePlayer wolf = seat(game, Role.WOLF, 1);
    GamePlayer seer = seat(game, Role.SEER, 2);
    assertFalse(RoleVisibility.canSee(game, table(game, List.of(wolf, seer)), wolf, seer));
  }

  @Test
  void masonSeesMason() {
    Game game = game();
    GamePlayer mason = seat(game, Role.MASON, 1);
    GamePlayer other = seat(game, Role.MASON, 2);
    assertTrue(RoleVisibility.canSee(game, table(game, List.of(mason, other)), mason, other));
  }

  @Test
  void masonDoesNotSeeWolf() {
    Game game = game();
    GamePlayer mason = seat(game, Role.MASON, 1);
    GamePlayer wolf = seat(game, Role.WOLF, 2);
    assertFalse(RoleVisibility.canSee(game, table(game, List.of(mason, wolf)), mason, wolf));
  }

  @Test
  void dorkyOutsidePackSeesNobodyAndIsUnseen() {
    Game game = game();
    GamePlayer dorky = seat(game, Role.DORKY, 1);
    GamePlayer wolf = seat(game, Role.WOLF, 2);
    Table table = table(game, List.of(dorky, wolf));
    assertFalse(RoleVisibility.canSee(game, table, dorky, wolf));
    assertFalse(RoleVisibility.canSee(game, table, wolf, dorky));
  }

  @Test
  void dorkyWhoPointedAWolfJoinsAndSeesTheWolves() {
    Game game = game();
    GamePlayer dorky = seat(game, Role.DORKY, 1);
    GamePlayer wolf = seat(game, Role.WOLF, 2);
    Table table = table(game, List.of(dorky, wolf), point(1, 2));
    assertTrue(RoleVisibility.canSee(game, table, dorky, wolf));
    assertTrue(RoleVisibility.canSee(game, table, wolf, dorky));
  }

  @Test
  void wolvesKnowDorky_wolfSeesDorkyButDorkyDoesNotSeeWolf() {
    Game game = game(GameSetting.WOLVES_KNOW_DORKY);
    GamePlayer dorky = seat(game, Role.DORKY, 1);
    GamePlayer wolf = seat(game, Role.WOLF, 2);
    Table table = table(game, List.of(dorky, wolf));
    assertTrue(RoleVisibility.canSee(game, table, wolf, dorky));
    assertFalse(RoleVisibility.canSee(game, table, dorky, wolf));
  }

  @Test
  void giudaSeesExactlyTheHashedWolf() {
    Game game = game();
    GamePlayer giuda = seat(game, Role.GIUDA, 1);
    GamePlayer wolf = seat(game, Role.WOLF, 2);
    GamePlayer berserker = seat(game, Role.BERSERKER, 3);
    GamePlayer seer = seat(game, Role.SEER, 4);
    Table table = table(game, List.of(giuda, wolf, berserker, seer));
    // core pack by seat: [2 wolf, 3 berserker]; index = hash of the game id mod 2
    int index = Math.floorMod(game.getId().hashCode(), 2);
    GamePlayer expected = index == 0 ? wolf : berserker;
    GamePlayer other = index == 0 ? berserker : wolf;
    assertEquals(expected.getSeat(), RoleVisibility.judasWolf(game, table).orElseThrow().seat());
    assertTrue(RoleVisibility.canSee(game, table, giuda, expected));
    assertFalse(RoleVisibility.canSee(game, table, giuda, other));
    assertFalse(RoleVisibility.canSee(game, table, giuda, seer));
  }

  @Test
  void nobodySeesGiuda() {
    Game game = game();
    GamePlayer giuda = seat(game, Role.GIUDA, 1);
    GamePlayer wolf = seat(game, Role.WOLF, 2);
    Table table = table(game, List.of(giuda, wolf));
    assertFalse(RoleVisibility.canSee(game, table, wolf, giuda));
  }

  @Test
  void deadTargetStaysHiddenToSeer() {
    Game game = game();
    GamePlayer seer = seat(game, Role.SEER, 1);
    GamePlayer dead = seat(game, Role.WOLF, 2);
    dead.setDeathRound(1);
    dead.setDeathPhase(GamePhase.DAY);
    dead.setDiedAt(Instant.now());
    assertFalse(RoleVisibility.canSee(game, table(game, List.of(seer, dead)), seer, dead));
  }
}
