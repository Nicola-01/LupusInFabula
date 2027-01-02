package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionOutcome;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import java.util.List;

/**
 * One row of the game log. actor null = hidden (the plague during the game); blocked and seenWolf null = hidden.
 * actors: the usernames of the attackers in a collective MAUL (the pack alive that night), else the single actor;
 * empty when the actor is hidden.
 * landedOn: the real target after a ferryman's swap, shown to the master and after the end (null if the same as target).
 * outcome: NOBODY_HOME, INVITED or SCORED, for who sees the night action (null otherwise).
 * seen: WATCH = the usernames that went to the watched player; TRACK = the houses the tracked player went to. [] = nobody;
 * null = not a WATCH/TRACK row, blocked, sent away (INVITED), a draft, or not visible to the viewer.
 */
public record LogEntryResponse(
    int round, GamePhase phase, GameSubPhase subphase, ActionType type, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String actor, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String target, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Boolean blocked, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Boolean seenWolf,
    List<String> actors,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String landedOn,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) ActionOutcome outcome,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) List<String> seen) {}
