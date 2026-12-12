import type { S } from "@/api/types";
import type { Arrow } from "@/pages/village/table/GameTable";

type Log = S["LogEntryResponse"];
type Player = S["GamePlayerResponse"];
type Subphase = S["GameStatusResponse"]["subphase"];

/** One (round, subphase) pair of the game: its log rows and the usernames dying there. */
export type ReplayStep = { round: number; subphase: Subphase; logs: Log[]; deaths: string[] };

const SUBPHASES: Subphase[] = ["NIGHT", "VOTE", "BALLOT_1", "BALLOT_2", "EXTRA"];
const rank = (s: Subphase) => SUBPHASES.indexOf(s);

export function buildReplay(logs: Log[], players: Player[]): ReplayStep[] {
  const steps = new Map<string, ReplayStep>();
  const stepAt = (round: number, subphase: Subphase) => {
    const key = `${round}-${rank(subphase)}`;
    let step = steps.get(key);
    if (!step) steps.set(key, (step = { round, subphase, logs: [], deaths: [] }));
    return step;
  };

  // logs keep their original order inside each step
  for (const log of logs) stepAt(log.round, log.subphase).logs.push(log);

  // a death can happen in a step without log rows (e.g. EXTRA); iterating by seat sorts the deaths
  for (const p of [...players].sort((a, b) => a.seat - b.seat)) {
    if (p.deathRound !== null && p.deathSubphase !== null) {
      stepAt(p.deathRound, p.deathSubphase).deaths.push(p.username);
    }
  }

  return [...steps.values()].sort((a, b) => a.round - b.round || rank(a.subphase) - rank(b.subphase));
}

/** The table is night or day: the night subphase is the night, every other subphase is a day. */
export function tablePhase(subphase: Subphase): "NIGHT" | "DAY" {
  return subphase === "NIGHT" ? "NIGHT" : "DAY";
}

/** Arrows of one step: votes as ink arrows voter -> target, other actions as evil arrows. Rows without both names are skipped. */
export function stepArrows(logs: Log[]): Arrow[] {
  return logs.flatMap((log) =>
    log.actor && log.target
      ? [{ from: log.actor, to: log.target, tone: log.type === "VOTE" ? ("ink" as const) : ("evil" as const) }]
      : [],
  );
}

/** Players as they were at the end of step i: deaths after it are undone. */
export function playersAt(players: Player[], steps: ReplayStep[], i: number): Player[] {
  return players.map((p) => {
    const at =
      p.deathRound !== null && p.deathSubphase !== null
        ? steps.findIndex((s) => s.round === p.deathRound && s.subphase === p.deathSubphase)
        : -1;
    return at !== -1 && at <= i ? p : { ...p, dead: false, deathPhase: null, deathRound: null, deathSubphase: null };
  });
}

/** Votes received per target in one step. */
export function stepCounts(logs: Log[]): Record<string, number> {
  const counts: Record<string, number> = {};
  for (const log of logs) if (log.type === "VOTE" && log.target) counts[log.target] = (counts[log.target] ?? 0) + 1;
  return counts;
}

/** Who goes to the next ballot: the two most voted, plus everyone tied with the second (or with the first if alone). */
/** The `places` most voted, plus everyone tied with the last of them (VOTE: two go to the ballot; BALLOT_1: the most voted, all of them on a tie). */
export function ballotCandidates(counts: Record<string, number>, places = 2): string[] {
  const sorted = Object.values(counts).sort((a, b) => b - a);
  if (sorted.length === 0) return [];
  const threshold = sorted[Math.min(places - 1, sorted.length - 1)];
  return Object.keys(counts).filter((name) => counts[name] >= threshold);
}
