package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;

/** A private answer: {@code player} asked (seer, medium or dorky) about {@code target} in {@code round}; {@code wolf} = the answer. */
public record PrivateInsightResponse(String player, int round, ActionType type, String target, boolean wolf) {}
