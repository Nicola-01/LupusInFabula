package dev.busato.lupus.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.busato.lupus.engine.roles.NoNightPower;
import dev.busato.lupus.exceptions.InvalidActionException;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RoleBehaviorTest {

  @Test
  void noNightPowerHasNoTargetsAndRejectsEveryAction() {
    Seat me = new Seat(1, UUID.randomUUID(), Role.FARMER, true);
    Seat other = new Seat(2, UUID.randomUUID(), Role.WOLF, true);
    Table t = new Table(2, List.of(me, other), List.of(), EnumSet.noneOf(GameSetting.class));
    RoleBehavior behavior = new NoNightPower();

    assertEquals(List.of(), behavior.targets(t, me, ActionType.PROTECT));
    assertThrows(
        InvalidActionException.class,
        () -> behavior.validate(t, me, new Action(1, ActionType.PROTECT, 2)));
  }
}
