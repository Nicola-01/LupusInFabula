package dev.busato.lupus.engine;

import java.util.List;
import java.util.Map;

/**
 * @param eliminated the seat sent to the stake, or null if another ballot is needed
 * @param candidates the candidates of the next ballot (empty if eliminated != null)
 * @param counts votes per target
 */
public record VoteOutcome(Integer eliminated, List<Integer> candidates, Map<Integer, Integer> counts) {}
