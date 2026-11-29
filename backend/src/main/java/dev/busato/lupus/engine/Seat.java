package dev.busato.lupus.engine;

import dev.busato.lupus.model.Role;
import java.util.UUID;

/** A seat at the table, as the engine sees it. Seats are numbered from 1 (GamePlayer.seat). */
public record Seat(int seat, UUID playerId, Role role, boolean alive) {}
