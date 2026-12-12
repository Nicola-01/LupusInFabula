package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.WinFaction;
import java.time.Instant;

/**
 * A game in the list. {@code master} = the caller is the master of the game. {@code masterColor} = color of the
 * game's master ({@code null} = default). {@code players} = number of seats; {@code round}, {@code phase},
 * {@code subphase} = where the game is now, or where it ended.
 */
public record GameSummaryResponse(
    String publicId,
    Instant startedAt,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Instant endedAt,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) WinFaction winner,
    boolean master,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String masterColor,
    int players,
    int round,
    GamePhase phase,
    GameSubPhase subphase) {}
