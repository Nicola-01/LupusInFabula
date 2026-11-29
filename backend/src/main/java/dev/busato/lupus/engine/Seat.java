package dev.busato.lupus.engine;

import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;
import java.util.UUID;

/**
 * A seat at the table, as the engine sees it. Seats are numbered from 1 (GamePlayer.seat).
 * deathRound is the round of the death, null if alive or unknown: the puppy's rule needs it.
 * deathSubphase is where the death happened (NIGHT, VOTE, BALLOT_x, EXTRA): the anointing replay needs it.
 */
public record Seat(int seat, UUID playerId, Role role, boolean alive, Integer deathRound, GameSubPhase deathSubphase) {

  /** A seat whose death round is not known (tests, and places that do not need it). */
  public Seat(int seat, UUID playerId, Role role, boolean alive) {
    this(seat, playerId, role, alive, null, null);
  }

  /** A seat with its death round, without the subphase (places that do not need it). */
  public Seat(int seat, UUID playerId, Role role, boolean alive, Integer deathRound) {
    this(seat, playerId, role, alive, deathRound, null);
  }
}
