package dev.busato.lupus.engine;

import java.util.List;
import java.util.Set;

/**
 * @param deaths seats that die after the vote (the eliminated one unless saved, Sam's revenge, anointed who spoke)
 * @param recorded automatic actions to save (e.g. the carpenter's LAST_CHANCE)
 * @param executed true if the eliminated seat really died at the stake (not saved by the carpenter): for the jester
 */
public record ExtraOutcome(Set<Integer> deaths, List<Action> recorded, boolean executed) {}
