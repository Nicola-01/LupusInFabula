package dev.busato.lupus.dto;

public record PlayerResponse(
    String username, @io.swagger.v3.oas.annotations.media.Schema(nullable = true) String color, String email) {}
