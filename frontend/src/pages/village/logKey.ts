import type { S } from "@/api/types";
import { actorsOf } from "@/pages/replay/buildReplay";

/** Stable React key of a log entry: its identity fields, the position only breaks ties. */
export const logKey = (log: S["LogEntryResponse"], index: number) =>
  [log.round, log.subphase, log.type, log.actor ?? "", log.target ?? "", index].join("|");

type Log = S["LogEntryResponse"];

/** Votes on the same target merged into one line (most voted first, then the other lines in order). */
export function groupVotes(logs: Log[]): { log: Log; actors: string[] }[] {
  const votes = new Map<string, { log: Log; actors: string[] }>();
  const rest: { log: Log; actors: string[] }[] = [];
  for (const log of logs) {
    const actors = actorsOf(log);
    if (log.type === "VOTE" && log.target && actors.length > 0) {
      const g = votes.get(log.target);
      if (g) g.actors.push(actors[0]);
      else votes.set(log.target, { log, actors: [actors[0]] });
    } else rest.push({ log, actors });
  }
  return [...[...votes.values()].sort((a, b) => b.actors.length - a.actors.length), ...rest];
}

/** Two SWAP (or two CHARM) rows of the same round, subphase and actor, with no redirect and the same blocked and outcome: one row, the second target in `also`. Order kept. */
export function mergePairs<T extends { log: Log; actors: string[] }>(rows: T[]): (T & { also: string[] })[] {
  const out: (T & { also: string[] })[] = [];
  const open = new Map<string, T & { also: string[] }>();
  for (const row of rows) {
    const { log } = row;
    const item = { ...row, also: [] as string[] };
    if ((log.type === "SWAP" || log.type === "CHARM") && log.landedOn === null && log.target !== null) {
      const key = [log.round, log.subphase, log.type, log.actor, log.blocked, log.outcome].join("|");
      const first = open.get(key);
      if (first) {
        first.also.push(log.target);
        open.delete(key);
        continue;
      }
      open.set(key, item);
    }
    out.push(item);
  }
  return out;
}
