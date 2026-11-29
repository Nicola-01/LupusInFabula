package dev.busato.lupus.service;

/**
 * Published after every successful step of a game (GamePlayService). {@code GameSocketHandler} listens to it
 * and sends {@code update} to the room after the commit, so the clients reload committed data.
 */
public record GameUpdatedEvent(String publicId) {}
