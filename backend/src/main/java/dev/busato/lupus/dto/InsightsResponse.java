package dev.busato.lupus.dto;

import java.util.List;

/** The private answers the viewer may read, and the rounds in which he was blocked (both empty if he may read none). */
public record InsightsResponse(List<PrivateInsightResponse> insights, List<BlockedResponse> blocked) {}
