package dev.busato.lupus.dto;

import java.util.List;

/** A player's statistics: games run as master (with a master, ended) and the games per role. */
public record StatisticResponse(long mastered, List<RoleStatResponse> roles) {}
