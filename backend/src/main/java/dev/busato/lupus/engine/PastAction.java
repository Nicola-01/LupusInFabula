package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;

/** An action already in the log (D10: the state of the powers is computed from these). */
public record PastAction(
    int round,
    GamePhase phase,
    GameSubPhase subphase,
    int actor,
    ActionType type,
    Integer target,
    boolean blocked) {}
