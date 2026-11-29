package dev.busato.lupus.engine;

import java.util.List;
import java.util.Set;

/**
 * What the stake does, decided in the request that elects the eliminated (rule 51).
 * @param deaths seats that die at the stake: the eliminated one, unless the carpenter saved himself
 * @param recorded automatic actions to save (the carpenter's LAST_CHANCE)
 * @param executed true if the eliminated seat really died at the stake: for the jester
 */
public record StakeOutcome(Set<Integer> deaths, List<Action> recorded, boolean executed) {}
