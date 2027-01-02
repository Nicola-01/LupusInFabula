package dev.busato.lupus.dto;

import java.util.List;

/**
 * The marks the viewer may read, in round order then log order. pointsNeeded = the points that make the vulture win, when the
 * viewer sees the vulture's points (the vulture, the master, or everybody after the end); null otherwise.
 */
public record MarksResponse(
    List<MarkResponse> marks,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) Integer pointsNeeded) {}
