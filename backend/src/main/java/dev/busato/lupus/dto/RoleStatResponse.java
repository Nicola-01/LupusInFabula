package dev.busato.lupus.dto;

import dev.busato.lupus.model.Role;
import dev.busato.lupus.model.WinFaction;

/** Games played and won with one role (ended games only). */
public record RoleStatResponse(Role role, WinFaction faction, long played, long wins) {}
