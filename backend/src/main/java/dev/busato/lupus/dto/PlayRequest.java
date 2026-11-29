package dev.busato.lupus.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Body of POST /game/actions/{publicId}. Which list is used depends on the subphase: {@code actions} for
 * NIGHT and EXTRA, {@code votes} for VOTE, BALLOT_1 and BALLOT_2. A null list means empty.
 */
public record PlayRequest(
    List<@Valid @NotNull ActionRequest> actions, List<@Valid @NotNull VoteRequest> votes) {}
