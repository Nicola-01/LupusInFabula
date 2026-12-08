package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.GameSubPhase;
import java.time.Instant;
import java.util.Set;

/** A game of the live board: {@code players} = number of seats. */
public record LiveGameResponse(
    String publicId,
    String master,
    @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String masterColor,
    Instant startedAt,
    int round,
    GamePhase phase,
    GameSubPhase subphase,
    int players,
    Set<GameSetting> settings) {}
