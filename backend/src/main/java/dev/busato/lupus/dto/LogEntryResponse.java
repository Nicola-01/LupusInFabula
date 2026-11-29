package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;

/** One row of the game log. actor null = hidden (the day plague during the game); blocked and seenWolf null = hidden. */
public record LogEntryResponse(
    int round, GamePhase phase, GameSubPhase subphase, ActionType type, String actor, String target, Boolean blocked, Boolean seenWolf) {}
