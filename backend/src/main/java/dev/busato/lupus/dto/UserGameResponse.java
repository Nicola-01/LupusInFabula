package dev.busato.lupus.dto;

import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;
import java.time.Instant;

/**
 * An ended game a player took part in. players = number of seats at the table. won = his role's faction is the winner
 * (a DRAW is never a win).
 */
public record UserGameResponse(
    String publicId, Instant startedAt, Instant endedAt, int rounds, int players, Role role, WinFaction faction, WinFaction winner, boolean won) {}
