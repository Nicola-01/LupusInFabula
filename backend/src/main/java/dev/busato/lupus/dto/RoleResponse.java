package dev.busato.lupus.dto;

import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.RoleType;
import dev.busato.lupus.model.WinFaction;
import java.util.Map;

/** A role as sent to the frontend. {@code name} is the enum constant ("WOLF"); {@code description} is keyed by language ("en", "it"). */
public record RoleResponse(
    Role name, RoleType type, WinFaction withWhoWins, int maxNumber, int minNumber, Map<String, String> description) {}
