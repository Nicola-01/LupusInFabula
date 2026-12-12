package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.WinFaction;
import java.util.List;

/**
 * State of the game after one step. {@code deaths} = who died in this step; {@code eliminated} and
 * {@code candidates} come from the vote; {@code winner} is null while the game goes on.
 */
public record PlayResponse(
    int round,
    GamePhase phase,
    GameSubPhase subphase,
    List<String> deaths,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String eliminated,
    List<String> candidates,
    List<InsightResponse> insights,
    List<String> toldBlocked,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) WinFaction winner) {}
