package dev.busato.lupus.engine;

/** One day vote: a seat (voter) votes for a seat (target). */
public record Vote(int voter, int target) {}
