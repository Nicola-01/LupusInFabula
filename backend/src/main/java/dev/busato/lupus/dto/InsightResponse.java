package dev.busato.lupus.dto;

/** Private answer of the seer or the medium: {@code player} asked about {@code target}, who is a wolf or not. */
public record InsightResponse(String player, String target, boolean wolf) {}
