package dev.busato.lupus.engine;

/** An action of the night, with its outcome: blocked = the actor was blocked and the effect did not happen. */
public record ResolvedAction(Action action, boolean blocked) {}
