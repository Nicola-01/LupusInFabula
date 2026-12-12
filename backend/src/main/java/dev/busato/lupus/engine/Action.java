package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionType;

/** An action sent for the current subphase: who (seat), what, on whom (seat, null = no target). */
public record Action(int actor, ActionType type, Integer target) {}
