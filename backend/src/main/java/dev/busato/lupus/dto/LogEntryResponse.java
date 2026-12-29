package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import java.util.List;

/**
 * One row of the game log. actor null = hidden (the day plague during the game); blocked and seenWolf null = hidden.
 * actors: the usernames of the attackers in a collective MAUL (the pack alive that night), else the single actor;
 * empty when the actor is hidden.
 */
public record LogEntryResponse(
    int round, GamePhase phase, GameSubPhase subphase, ActionType type, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String actor, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String target, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Boolean blocked, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Boolean seenWolf,
    List<String> actors) {}
