import { ApiError } from "@/api/client";
import type { S } from "@/api/types";
import type { TranslateFn } from "@/i18n";
import { errorText } from "@/lib/errors";

export type Role = S["RoleResponse"];
export type Counts = Record<string, number>;
export type SettingName = NonNullable<S["CreateGameRequest"]["settings"]>[number];
export type Problem = { message: string; errors?: Record<string, string> };

export const STEPS = [
  { key: "players", title: "newGame.step.players", hint: "newGame.step.players.hint" },
  { key: "roles", title: "newGame.step.roles", hint: "newGame.step.roles.hint" },
  { key: "options", title: "newGame.step.options", hint: "newGame.step.options.hint" },
  { key: "summary", title: "newGame.step.summary", hint: "newGame.step.summary.hint" },
] as const;
export type StepKey = (typeof STEPS)[number]["key"];

export const MIN_MINUTES = 1;
export const MAX_MINUTES = 30;
const TAU = Math.PI * 2;

/** Unknown or missing ?step= falls back to the first step. */
export function parseStep(value: string | null): StepKey {
  return STEPS.find((s) => s.key === value)?.key ?? "players";
}

/** Moves the item at `from` to index `to` (the others shift). Same array back when nothing moves. */
export function moveItem<T>(list: T[], from: number, to: number): T[] {
  if (from < 0 || to < 0 || from >= list.length || to >= list.length || from === to) return list;
  const next = [...list];
  const [item] = next.splice(from, 1);
  next.splice(to, 0, item);
  return next;
}

/** Seat under a point, given as an offset from the table centre. Seat 0 is at the top, seats run clockwise. */
export function seatIndexAt(dx: number, dy: number, count: number): number {
  const theta = Math.atan2(dx, -dy);
  const angle = theta < 0 ? theta + TAU : theta;
  return Math.round(angle / (TAU / count)) % count;
}

/** Keeps the timer in the 1-30 range; a non-number (empty field) becomes the minimum. */
export function clampMinutes(value: number): number {
  if (!Number.isFinite(value)) return MIN_MINUTES;
  return Math.min(MAX_MINUTES, Math.max(MIN_MINUTES, Math.round(value)));
}

export function toProblem(e: unknown, t: TranslateFn): Problem {
  return { message: errorText(e, t), errors: e instanceof ApiError ? e.errors : undefined };
}

/** One more copy, up to the maximum; the first add puts the minimum (e.g. 2 masons). */
export function addOne(counts: Counts, role: Role): Counts {
  const n = counts[role.name] ?? 0;
  return { ...counts, [role.name]: Math.min(role.maxNumber, Math.max(role.minNumber, n + 1)) };
}

/** One copy less; below the minimum the role goes back to zero. */
export function removeOne(counts: Counts, role: Role): Counts {
  const n = (counts[role.name] ?? 0) - 1;
  return { ...counts, [role.name]: n < role.minNumber ? 0 : n };
}

export function zeroCounts(roles: Role[]): Counts {
  return Object.fromEntries(roles.map((r) => [r.name, 0]));
}

/** A full count map for every role, with the given counts filled in. */
export function countsFrom(roles: Role[], comp: Counts): Counts {
  return { ...zeroCounts(roles), ...comp };
}

export function nonZero(counts: Counts): Counts {
  return Object.fromEntries(Object.entries(counts).filter(([, n]) => n > 0));
}

export function totalOf(counts: Counts): number {
  return Object.values(counts).reduce((sum, n) => sum + n, 0);
}

/** True when both maps hold the same non-zero counts. */
export function sameCounts(a: Counts, b: Counts): boolean {
  const x = nonZero(a);
  const y = nonZero(b);
  const keys = Object.keys(x);
  return keys.length === Object.keys(y).length && keys.every((k) => x[k] === y[k]);
}

export function addNames(list: string[], names: string[]): string[] {
  return [...list, ...names.filter((n) => !list.includes(n))];
}

export function removeNames(list: string[], names: string[]): string[] {
  return list.filter((n) => !names.includes(n));
}

/** The create body. timerMinutes is left out when the timer is off (the schema makes it optional). */
export function buildCreateBody(
  players: string[],
  counts: Counts,
  settings: SettingName[],
  timer: { on: boolean; minutes: number },
): S["CreateGameRequest"] {
  return {
    players,
    roles: nonZero(counts),
    settings,
    ...(timer.on ? { timerMinutes: clampMinutes(timer.minutes) } : {}),
  };
}
