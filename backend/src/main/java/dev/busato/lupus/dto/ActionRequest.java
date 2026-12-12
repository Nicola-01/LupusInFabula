package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** A night action or an extra action sent by the master. {@code target} null = no target. */
public record ActionRequest(@NotBlank String actor, @NotNull ActionType type, String target) {}
