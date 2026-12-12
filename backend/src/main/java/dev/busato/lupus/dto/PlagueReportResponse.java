package dev.busato.lupus.dto;

/** Reports against an anointed player: {@code needed} = more than half of the living players. */
public record PlagueReportResponse(String target, int reports, int needed) {}
