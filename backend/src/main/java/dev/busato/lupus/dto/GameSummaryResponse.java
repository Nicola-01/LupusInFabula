package dev.busato.lupus.dto;

import dev.busato.lupus.model.WinFaction;
import java.time.Instant;

/** A game in the list. {@code master} = the caller is the master of the game. */
public record GameSummaryResponse(
    String publicId, Instant startedAt, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Instant endedAt, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) WinFaction winner, boolean master) {}
