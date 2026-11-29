package dev.busato.lupus.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Body of POST /login. {@code user} is the username or the email. {@code keepLogged} may be omitted
 * (= false). It is a {@code Boolean}: Jackson 3 fails on a missing primitive {@code boolean}.
 */
public record LoginRequest(@NotBlank String user, @NotBlank String password, Boolean keepLogged) {}
