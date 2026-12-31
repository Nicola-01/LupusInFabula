import type { S } from "@/api/types";
import type { Arrow } from "@/pages/village/table/GameTable";

type Log = S["LogEntryResponse"];
type Player = S["GamePlayerResponse"];
type Subphase = S["GameStatusResponse"]["subphase"];

/** One (round, subphase) pair of the game: its log rows and the usernames dying there. */
export type ReplayStep = { round: number; subphase: Subphase; logs: Log[]; deaths: string[] };

const SUBPHASES: Subphase[] = ["NIGHT", "VOTE", "BALLOT_1", "BALLOT_2", "EXTRA"];
/** Order of a subphase inside a round (NIGHT, VOTE, BALLOT_1, BALLOT_2, EXTRA). */
export const rank = (s: Subphase) => SUBPHASES.indexOf(s);

export function buildReplay(logs: Log[], players: Player[], round = 1): ReplayStep[] {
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

  // a skipped day records nothing, but it is a stop of the story: every round before the current one had its day
  for (let r = 1; r < round; r++) stepAt(r, "VOTE");

  return [...steps.values()].sort((a, b) => a.round - b.round || rank(a.subphase) - rank(b.subphase));
}

/** The table is night or day: the night subphase is the night, every other subphase is a day. */
export function tablePhase(subphase: Subphase): "NIGHT" | "DAY" {
  return subphase === "NIGHT" ? "NIGHT" : "DAY";
}

/** Usernames the plague killed by day (a night PLAGUE row only anoints). */
export const plagueVictims = (logs: Log[]): Set<string> =>
  new Set(logs.flatMap((log) => (log.type === "PLAGUE" && log.phase === "DAY" && log.target ? [log.target] : [])));

/** Who acted in a row: the whole pack for a collective MAUL, otherwise the single actor; none when hidden. */
export const actorsOf = (log: Log): string[] => (log.actors.length > 0 ? log.actors : log.actor ? [log.actor] : []);

/** Arrows of one step: votes as ink arrows voter -> target, other actions as evil arrows, one per actor. Rows without a target, day plagues and last chances are skipped. */
export function stepArrows(logs: Log[]): Arrow[] {
  return logs.flatMap((log) => {
    const target = log.target;
    // a day PLAGUE row is a death told by the mask: its actor is always the spreader, even when he is the one who died
    // a LAST_CHANCE row always targets the carpenter himself
    if (!target || log.type === "LAST_CHANCE" || (log.type === "PLAGUE" && log.phase === "DAY")) return [];
    const tone = log.type === "VOTE" ? ("ink" as const) : ("evil" as const);
    return actorsOf(log).map((from) => ({ from, to: target, tone }));
  });
}

/** The nearest alive seat on each side of `name` (circular, the dead skipped). Mirrors DayResolver.nearestAlive. */
function nearestAlive(seats: Player[], alive: Set<string>, name: string): string[] {
  const n = seats.length;
  const index = seats.findIndex((p) => p.username === name);
  const found: string[] = [];
  for (const step of [-1, 1]) {
    for (let k = 1; k < n; k++) {
      const candidate = seats[(index + k * step + n) % n].username;
      if (alive.has(candidate)) {
        found.push(candidate);
        break;
      }
    }
  }
  return found;
}

/** The anointed alive at the end of step i, in seat order. Mirrors DayResolver.anointedToday, replayed step by step. */
export function anointedAt(players: Player[], steps: ReplayStep[], i: number): string[] {
  if (!steps[i]) return [];
  const { round: r, subphase } = steps[i];
  const seats = [...players].sort((a, b) => a.seat - b.seat);
  // dead since the previous night, or killed in this round's night: not alive at dawn
  const deadAtDawn = (p: Player) => p.deathRound !== null && (p.deathRound < r || (p.deathRound === r && p.deathSubphase === "NIGHT"));
  const alive = new Set(seats.filter((p) => !deadAtDawn(p)).map((p) => p.username));
  const anointed = new Set<string>();

  // the night's last PLAGUE that was not blocked
  let nightTarget: string | null = null;
  for (const log of steps.find((s) => s.round === r && s.subphase === "NIGHT")?.logs ?? []) {
    if (log.type === "PLAGUE" && log.phase === "NIGHT" && log.blocked !== true) nightTarget = log.target;
  }
  if (nightTarget !== null && alive.has(nightTarget)) anointed.add(nightTarget);

  for (const step of steps.slice(0, i + 1)) {
    if (step.round !== r || step.subphase === "NIGHT") continue;
    if (step.subphase === "EXTRA") {
      // the stake victims die before the EXTRA plagues: they do not pass the plague on
      const plagued = step.logs.filter((log) => log.type === "PLAGUE").map((log) => log.target);
      for (const name of step.deaths) if (!plagued.includes(name)) alive.delete(name);
    }
    for (const log of step.logs) {
      if (log.type !== "PLAGUE" || !log.target || !seats.some((p) => p.username === log.target)) continue;
      alive.delete(log.target);
      for (const name of nearestAlive(seats, alive, log.target)) anointed.add(name);
    }
  }

  // whoever is dead at the end of step i is no longer anointed (not alive)
  const deadAtEnd = (p: Player) =>
    p.deathRound !== null && (p.deathRound < r || (p.deathRound === r && p.deathSubphase !== null && rank(p.deathSubphase) <= rank(subphase)));
  return seats.filter((p) => anointed.has(p.username) && !deadAtEnd(p)).map((p) => p.username);
}

/** The anointed of step i who were not anointed in step i-1 of the same round (all of them at the first step of a round). */
export function newlyAnointed(players: Player[], steps: ReplayStep[], i: number): string[] {
  const now = anointedAt(players, steps, i);
  if (i === 0 || steps[i - 1].round !== steps[i].round) return now;
  const before = new Set(anointedAt(players, steps, i - 1));
  return now.filter((name) => !before.has(name));
}

/** Players as they were at the end of step i: deaths after it are undone; `anointed` is the plague's state then. */
export function playersAt(players: Player[], steps: ReplayStep[], i: number): Player[] {
  const anointed = new Set(anointedAt(players, steps, i));
  return players.map((p) => {
    const at =
      p.deathRound !== null && p.deathSubphase !== null
        ? steps.findIndex((s) => s.round === p.deathRound && s.subphase === p.deathSubphase)
        : -1;
    const base = at !== -1 && at <= i ? p : { ...p, dead: false, deathPhase: null, deathRound: null, deathSubphase: null };
    return { ...base, anointed: anointed.has(p.username) };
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
