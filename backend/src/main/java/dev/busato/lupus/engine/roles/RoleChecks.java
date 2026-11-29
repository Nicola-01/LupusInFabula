package dev.busato.lupus.engine.roles;

import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import java.util.List;

/** Target lists shared by the night roles, ascending by seat number. */
final class RoleChecks {

  private RoleChecks() {}

  /** Alive seats, the candidates of most powers. */
  static List<Integer> alive(Table table) {
    return table.alive().stream().map(Seat::seat).toList();
  }

  /** Alive seats except the actor himself. */
  static List<Integer> aliveOthers(Table table, Seat me) {
    return alive(table).stream().filter(s -> s != me.seat()).toList();
  }
}
