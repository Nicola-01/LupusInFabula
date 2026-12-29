package dev.busato.lupus.dto;

import dev.busato.lupus.model.ActionType;
import java.util.List;

/**
 * One thing the master can send now. VOTE = every actor votes; MAUL = one of the actors acts; the others =
 * the single actor. {@code required} false = may be omitted (the sheriff may not shoot). {@code collective} true = the
 * MAUL of the whole pack: the actor sent is ignored and the server picks the wolf (no illusionist or kamikaze in the deck,
 * more than one wolf can attack, none has an explore or a rage: otherwise the attacker alone decides).
 */
public record ActionOptionResponse(
    ActionType type, List<String> actors, List<String> targets, boolean required, boolean collective) {}
