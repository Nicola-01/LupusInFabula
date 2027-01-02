package dev.busato.lupus.dto;

import dev.busato.lupus.model.GamePhase;
import dev.busato.lupus.model.GameSubPhase;
import java.util.List;

/**
 * What can be sent now, for GET /game/actions/{publicId}. Empty when the game is over. {@code pending} and
 * {@code plagueReports} are used by MASTER_FREE only (empty in a game with a master). {@code pack}: the living pack
 * (usernames by seat) for a pack member while the pack may attack tonight, so he sees who has not agreed; else empty.
 * {@code confirmed} out of {@code confirmTotal}: how many players have confirmed the running step in MASTER_FREE
 * (numbers only, the same for every player); both 0 with a master, in EXTRA and when the game is over.
 */
public record ActionsResponse(
    int round,
    GamePhase phase,
    GameSubPhase subphase,
    List<ActionOptionResponse> actions,
    List<PendingResponse> pending,
    List<PlagueReportResponse> plagueReports,
    List<String> pack,
    int confirmed,
    int confirmTotal) {}
