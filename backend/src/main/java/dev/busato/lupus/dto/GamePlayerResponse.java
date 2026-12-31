package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.Role;

/**
 * A seat of a game. {@code role} is null when the caller can't see it; {@code deathSubphase} is null while alive.
 * {@code anointed} = alive and anointed today (public).
 */
public record GamePlayerResponse(
    String username, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String color, int seat, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Role role, boolean dead, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Integer deathRound, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) GamePhase deathPhase, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) GameSubPhase deathSubphase, boolean anointed) {}
