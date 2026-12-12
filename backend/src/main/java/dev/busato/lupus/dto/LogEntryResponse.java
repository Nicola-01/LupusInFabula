package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;

/** One row of the game log. actor null = hidden (the day plague during the game); blocked and seenWolf null = hidden. */
public record LogEntryResponse(
    int round, GamePhase phase, GameSubPhase subphase, ActionType type, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String actor, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String target, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Boolean blocked, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Boolean seenWolf) {}
