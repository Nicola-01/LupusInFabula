package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import java.util.List;

/** What the master can send in the current subphase, for GET /game/actions/{publicId}. Empty when the game is over. */
public record ActionsResponse(
    int round, GamePhase phase, GameSubPhase subphase, List<ActionOptionResponse> actions) {}
