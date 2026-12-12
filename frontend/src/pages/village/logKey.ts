import type { S } from "@/api/types";

/** Stable React key of a log entry: its identity fields, the position only breaks ties. */
export const logKey = (log: S["LogEntryResponse"], index: number) =>
  [log.round, log.subphase, log.type, log.actor ?? "", log.target ?? "", index].join("|");

type Log = S["LogEntryResponse"];

/** Votes on the same target merged into one line (most voted first, then the other lines in order). */
export function groupVotes(logs: Log[]): { log: Log; actors: string[] }[] {
  const votes = new Map<string, { log: Log; actors: string[] }>();
  const rest: { log: Log; actors: string[] }[] = [];
  for (const log of logs) {
    if (log.type === "VOTE" && log.target && log.actor) {
      const g = votes.get(log.target);
      if (g) g.actors.push(log.actor);
      else votes.set(log.target, { log, actors: [log.actor] });
    } else rest.push({ log, actors: log.actor ? [log.actor] : [] });
  }
  return [...[...votes.values()].sort((a, b) => b.actors.length - a.actors.length), ...rest];
}
