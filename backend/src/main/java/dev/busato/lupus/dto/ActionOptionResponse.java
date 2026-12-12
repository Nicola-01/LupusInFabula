package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;
import java.util.List;

/**
 * One thing the master can send now. VOTE = every actor votes; MAUL = one of the actors acts; the others =
 * the single actor. {@code required} false = may be omitted (the sheriff may not shoot).
 */
public record ActionOptionResponse(ActionType type, List<String> actors, List<String> targets, boolean required) {}
