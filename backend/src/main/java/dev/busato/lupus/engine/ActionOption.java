package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionType;
import java.util.List;

/**
 * One thing that can be done now. VOTE: every actor must vote. MAUL: exactly one of the actors acts.
 * Others: the single actor. required=false: may be omitted.
 * RAGE: the berserker sends two, instead of the pack's MAUL. The pack sends one attack: a MAUL,
 * an EXPLORE, or two RAGE; when EXPLORE or RAGE is offered, none of the three is required.
 */
public record ActionOption(ActionType type, List<Integer> actors, List<Integer> targets, boolean required) {}
