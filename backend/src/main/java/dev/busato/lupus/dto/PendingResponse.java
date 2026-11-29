package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;

/** A confirmation not resolved yet ({@code target} null = no target). Names, not seats. */
public record PendingResponse(String sender, ActionType type, String actor, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String target) {}
