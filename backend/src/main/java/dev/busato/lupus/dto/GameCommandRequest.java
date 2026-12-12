package dev.busato.lupus.dto;

import dev.busato.lupus.model.GameCommand;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Body of POST /game/status/{publicId}. {@code minutes} is used by TIMER_EXTEND only (1-10). */
public record GameCommandRequest(@NotNull GameCommand command, @Min(1) @Max(10) Integer minutes) {}
