package dev.busato.lupus.dto;

import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.RoleType;
import dev.busato.lupus.model.WinFaction;
import java.util.Map;

/**
 * A role as sent to the frontend. {@code name} is the enum constant ("WOLF"). Both texts are
 * keyed by language ("en", "it"): {@code shortDescription} is the short card text (about 120
 * chars), {@code description} the full rules of the role.
 */
public record RoleResponse(
    Role name,
    RoleType type,
    WinFaction withWhoWins,
    int maxNumber,
    int minNumber,
    Map<String, String> shortDescription,
    Map<String, String> description) {}
