package dev.busato.lupus.service;

/**
 * Published after every successful step of a game (GamePlayService). Nobody listens yet: the WebSocket
 * of the live game will, to tell the clients to reload.
 */
public record GameUpdatedEvent(String publicId) {}
