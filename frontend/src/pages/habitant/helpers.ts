import type { S } from "@/api/types";

type RoleStat = S["RoleStatResponse"];

/** Totals over every role entry. */
export function summarize(roles: RoleStat[]) {
  const played = roles.reduce((sum, r) => sum + r.played, 0);
  const wins = roles.reduce((sum, r) => sum + r.wins, 0);
  return { played, wins };
}

/** "1 h 05 min" or "42 min" from two ISO date-times; "" if either is missing or invalid. */
export function duration(start: string, end: string): string {
  const min = Math.round((Date.parse(end) - Date.parse(start)) / 60000);
  if (!Number.isFinite(min) || min < 0) return "";
  return min >= 60 ? `${Math.floor(min / 60)} h ${String(min % 60).padStart(2, "0")} min` : `${min} min`;
}
