package dev.busato.lupus.dto;

/** GET /api/session. {@code gamemaster} is the publicId of the unfinished game the user masters, or null. */
public record SessionResponse(PlayerResponse user, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String gamemaster) {}
