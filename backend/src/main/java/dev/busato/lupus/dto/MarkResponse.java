package dev.busato.lupus.dto;

import dev.busato.lupus.model.MarkType;

/**
 * One sign on the table. owner = the player who left it (null = hidden: a charm seen by the charmed player only);
 * target = the seat it points at (the real one); round = the night it counts from.
 */
public record MarkResponse(
    MarkType type,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String owner,
    String target,
    int round) {}
