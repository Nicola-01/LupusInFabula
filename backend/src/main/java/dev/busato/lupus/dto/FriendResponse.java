package dev.busato.lupus.dto;

import java.time.LocalDate;

/** A friend: {@code commonGames} = games both played in, {@code since} = day the friendship was added. */
public record FriendResponse(String username, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String color, Long commonGames, LocalDate since) {}
