package dev.busato.lupus.dto;

/** {@code player} was blocked by the illusionist in {@code round}: he is told in the morning, even without an action. */
public record BlockedResponse(String player, int round) {}
