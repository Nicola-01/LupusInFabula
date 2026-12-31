import type { SeatInfo } from "./GameTable";

// What the last table on screen showed, so a death is animated only when it happens: not on page load, and not when the
// table remounts. Module level: a phase change swaps the table for a new one (as `leaving` in GameTable.tsx), so the
// memory has to outlive the component.
type Shown = { table: string; seats: Map<string, { dead: boolean; anointed: boolean }> };
let shown: Shown | null = null;

/** Identity of a table: its seats in order. */
export const tableId = (seats: SeatInfo[]) => seats.map((s) => s.username).join(",");

/** Called after each commit of a table (GameTable). */
export function rememberTable(seats: SeatInfo[]) {
  shown = { table: tableId(seats), seats: new Map(seats.map((s) => [s.username, { dead: s.dead, anointed: !!s.anointed }])) };
}

const seatShown = (username: string, table: string) => (shown?.table === table ? shown.seats.get(username) : undefined);

/** The seat was alive on the table last shown. */
export const wasAlive = (username: string, table: string) => {
  const seat = seatShown(username, table);
  return seat !== undefined && !seat.dead;
};

/** The seat was alive and not anointed on the table last shown. */
export const wasClean = (username: string, table: string) => {
  const seat = seatShown(username, table);
  return seat !== undefined && !seat.dead && !seat.anointed;
};
