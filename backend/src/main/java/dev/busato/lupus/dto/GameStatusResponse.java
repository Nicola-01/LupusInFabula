package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.WinFaction;
import java.time.Instant;
import java.util.Set;

/**
 * Public state of a game: {@code master} = username of the master, {@code winner} null while in progress.
 * {@code timerMinutes} and {@code deadline} are null without a timer (the deadline also when none is running).
 */
public record GameStatusResponse(
    String publicId,
    String master,
    int round,
    GamePhase phase,
    GameSubPhase subphase,
    Instant startedAt,
    Instant endedAt,
    WinFaction winner,
    Set<GameSetting> settings,
    Integer timerMinutes,
    Instant deadline) {}
