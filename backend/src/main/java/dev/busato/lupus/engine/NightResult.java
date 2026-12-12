package dev.busato.lupus.engine;

import java.util.List;
import java.util.Set;

/**
 * What happened during the night.
 *
 * @param toldBlocked seats told in the morning that they were blocked (empty with ILLUSIONIST_BLOCK)
 */
public record NightResult(
    List<ResolvedAction> actions,
    Set<Integer> deaths,
    List<Insight> insights,
    Integer anointed,
    Set<Integer> toldBlocked) {}
