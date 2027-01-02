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

/** Swaps item i with its neighbour on a ring (dir -1 / 1, wrapping): a one-seat move round the table. */
export function swapAround<T>(list: T[], i: number, dir: -1 | 1): T[] {
  const j = (i + dir + list.length) % list.length;
  const next = [...list];
  [next[i], next[j]] = [next[j], next[i]];
  return next;
}

/** Seat under a point, given as an offset from the table centre. Seat 0 is at the top, seats run clockwise. */
export function seatIndexAt(dx: number, dy: number, count: number): number {
  const theta = Math.atan2(dx, -dy);
  const angle = theta < 0 ? theta + TAU : theta;
  return Math.round(angle / (TAU / count)) % count;
}

/**
 * Screen offset (px, from the seat centre) of a move arrow: pulled towards the table centre, then shifted
 * along the ring (dir -1 = anticlockwise, 1 = clockwise). Inside the ring, so it is never clipped at the sides.
 */
export function arrowOffset(deg: number, dir: -1 | 1, inward = 70, along = 26): { left: number; top: number } {
  const a = (deg * Math.PI) / 180;
  return {
    left: Math.round(-Math.sin(a) * inward + dir * Math.cos(a) * along),
    top: Math.round(Math.cos(a) * inward + dir * Math.sin(a) * along),
  };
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

export const MIN_PLAYERS = 5;
export type StepBlock = { key: string; params?: Record<string, string | number> };

/** Why the wizard can't leave this step (null = ok). The summary step reports the first problem of any step. */
export function stepProblem(step: StepKey, s: { players: string[]; me: string; counts: Counts; settings: SettingName[] }): StepBlock | null {
  const n = s.players.length;
  const cards = totalOf(s.counts);
  if (step === "players") return n < MIN_PLAYERS ? { key: "newGame.block.minPlayers", params: { n: MIN_PLAYERS } } : null;
  if (step === "roles") return cards < n ? { key: "newGame.block.fewCards", params: { cards, players: n } } : null;
  if (step === "options") {
    const free = s.settings.includes("MASTER_FREE");
    const seated = s.players.includes(s.me);
    if (free && !seated) return { key: "newGame.block.masterFreeSeat" };
    if (!free && seated) return { key: "newGame.block.masterSeated" };
    return null;
  }
  return stepProblem("players", s) ?? stepProblem("roles", s) ?? stepProblem("options", s);
}

/**
 * Settings the wizard forces on: LARGER_ROLE_NUMBER when the deck has more cards than players,
 * MASTER_FREE when the creator (`me`) is seated (they play too, so there is no master).
 * Returns the same array when nothing is added.
 */
export function withForced(settings: SettingName[], counts: Counts, players: string[], me: string): SettingName[] {
  const forced = [...settings];
  if (totalOf(counts) > players.length && !forced.includes("LARGER_ROLE_NUMBER")) forced.push("LARGER_ROLE_NUMBER");
  if (players.includes(me) && !forced.includes("MASTER_FREE")) forced.push("MASTER_FREE");
  return forced.length === settings.length ? settings : forced;
}

export type Prefill = { players: string[]; counts: Counts; settings: SettingName[]; timerMinutes: number | null };

/** The wizard state that repeats a past game: same seats, deck, settings and timer. */
export function prefillFrom(
  status: S["GameStatusResponse"],
  players: S["GamePlayerResponse"][],
  configuration: S["ConfigurationResponse"],
): Prefill {
  return {
    players: [...players].sort((a, b) => a.seat - b.seat).map((p) => p.username),
    counts: configuration.deck,
    settings: status.settings,
    timerMinutes: status.timerMinutes,
  };
}
