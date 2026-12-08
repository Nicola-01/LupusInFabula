package dev.busato.lupus.dto;

import jakarta.validation.constraints.Pattern;

/** Body of PUT /user/me/color; null resets to the default color. */
public record ColorRequest(@Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "a color like #e11d48") String color) {}
