import type { S } from "@/api/types";
import { ballotCandidates, rank, stepCounts } from "@/pages/replay/buildReplay";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];
type Log = S["LogEntryResponse"];
type Play = S["PlayResponse"];

/** The banner's data: the server's play result, plus the usernames newly anointed by the plague (from the public `anointed` flag). */
export type StepResult = Play & { anointed: string[] };

/** One load of the game: what the page reads from the server (public data only). */
export type Snapshot = { status: Status; players: Player[]; logs: Log[] };

const VOTE_SUBPHASES: string[] = ["VOTE", "BALLOT_1", "BALLOT_2"];
/** A round position as one number: rounds first, then the subphase order. */
export const position = (s: Status) => s.round * 10 + rank(s.subphase);

/**
 * The result banner of a step that just closed, built from two consecutive loads (the same for every player with the page open).
 * Null when nothing was closed: no forward move, no new death, no new winner. insights and toldBlocked are private, so they stay empty.
 * anointed: the players anointed since the last load, in seat order (a new anointing is public).
 */
export function stepResult(before: Snapshot, after: Snapshot): StepResult | null {
  const b = before.status;
  const a = after.status;
  const moved = position(a) > position(b);
  const newDead = after.players
    .filter((p) => p.dead && !before.players.find((q) => q.username === p.username)?.dead)
    .sort((x, y) => x.seat - y.seat);
  const newAnointed = after.players
    .filter((p) => p.anointed && !before.players.find((q) => q.username === p.username)?.anointed)
    .sort((x, y) => x.seat - y.seat);
  const newWinner = a.winner !== null && b.winner === null;
  if (!moved && newDead.length === 0 && !newWinner) return null;

  const newRows = after.logs.slice(before.logs.length);
  let eliminated: string | null = null;
  if (VOTE_SUBPHASES.includes(b.subphase)) {
    // the stake: a new death in EXTRA, or the carpenter who survives it (a new LAST_CHANCE row)
    eliminated = newDead.find((p) => p.deathSubphase === "EXTRA")?.username ?? newRows.find((l) => l.type === "LAST_CHANCE")?.actor ?? null;
  }

  // the ballot: two go on after the vote, one after the first ballot (as PastStep shows it)
  let candidates: string[] = [];
  if (moved && (a.subphase === "BALLOT_1" || a.subphase === "BALLOT_2") && (b.subphase === "VOTE" || b.subphase === "BALLOT_1")) {
    const closed = after.logs.filter((l) => l.round === b.round && l.subphase === b.subphase);
    candidates = ballotCandidates(stepCounts(closed), b.subphase === "VOTE" ? 2 : 1);
  }

  return {
    round: a.round,
    phase: a.phase,
    subphase: a.subphase,
    winner: a.winner,
    deaths: newDead.map((p) => p.username),
    anointed: newAnointed.map((p) => p.username),
    eliminated,
    candidates,
    insights: [],
    toldBlocked: [],
  };
}
