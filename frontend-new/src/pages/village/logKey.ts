import type { S } from "@/api/types";

/** Stable React key of a log entry: its identity fields, the position only breaks ties. */
export const logKey = (log: S["LogEntryResponse"], index: number) =>
  [log.round, log.subphase, log.type, log.actor ?? "", log.target ?? "", index].join("|");
