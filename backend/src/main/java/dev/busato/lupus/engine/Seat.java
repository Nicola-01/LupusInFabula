package dev.busato.lupus.engine;

import dev.busato.lupus.model.Role;
import java.util.UUID;

/**
 * A seat at the table, as the engine sees it. Seats are numbered from 1 (GamePlayer.seat).
 * deathRound is the round of the death, null if alive or unknown: the puppy's rule needs it.
 */
public record Seat(int seat, UUID playerId, Role role, boolean alive, Integer deathRound) {

  /** A seat whose death round is not known (tests, and places that do not need it). */
  public Seat(int seat, UUID playerId, Role role, boolean alive) {
    this(seat, playerId, role, alive, null);
  }
}
