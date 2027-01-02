import type { S } from "@/api/types";

type Mark = S["MarkResponse"];

/** One private line above the actions: what the viewer's own role knows (charmed count, the free ones, being hunted, a bet, the points needed). */
export type Note =
  | { kind: "charmCount"; done: number; total: number; free: string[] }
  | { kind: "youAreCharmed" }
  | { kind: "hunted"; name: string }
  | { kind: "bet"; name: string }
  | { kind: "points"; done: number; needed: number };

/** The notes of the marks the server sent to the viewer. Dead players are not counted. */
export function roleNotes(marks: Mark[], pointsNeeded: number | null, players: S["GamePlayerResponse"][], me?: string): Note[] {
  const notes: Note[] = [];
  const charmed = marks.filter((m) => m.type === "CHARMED");
  const owned = charmed.filter((m) => m.owner !== null);
  // the piper sees who he charmed; the charmed player sees only his own mark, with no owner
  if (owned.length > 0) {
    const owner = owned[0].owner;
    const living = [...players].sort((a, b) => a.seat - b.seat).filter((p) => !p.dead && p.username !== owner);
    const isCharmed = (name: string) => owned.some((m) => m.target === name);
    notes.push({
      kind: "charmCount",
      done: living.filter((p) => isCharmed(p.username)).length,
      total: living.length,
      free: living.filter((p) => !isCharmed(p.username)).map((p) => p.username),
    });
  } else if (charmed.length > 0 && charmed.every((m) => m.target === me)) {
    notes.push({ kind: "youAreCharmed" });
  }
  for (const m of marks) {
    if (m.type === "HUNTED") notes.push({ kind: "hunted", name: m.target });
    if (m.type === "BET") notes.push({ kind: "bet", name: m.target });
  }
  if (pointsNeeded !== null) {
    notes.push({ kind: "points", done: marks.filter((m) => m.type === "POINT").length, needed: pointsNeeded });
  }
  return notes;
}
