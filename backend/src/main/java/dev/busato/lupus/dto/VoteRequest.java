package dev.busato.lupus.dto;

import jakarta.validation.constraints.NotBlank;

/** One day vote: {@code voter} votes for {@code target} (usernames). */
public record VoteRequest(@NotBlank String voter, @NotBlank String target) {}
