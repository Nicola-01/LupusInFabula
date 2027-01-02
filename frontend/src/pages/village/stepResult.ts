import type { S } from "@/api/types";
import { ballotCandidates, buildReplay, newlyAnointed, rank, stepCounts, type ReplayStep } from "@/pages/replay/buildReplay";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];
type Log = S["LogEntryResponse"];
type Insights = S["InsightsResponse"];

/** The result strip: the closed step (the last one finished), plus the deaths and anointings already recorded in the open one. */
export type StepResult = {
  round: number;
  subphase: Status["subphase"];
  winner: Status["winner"];
  deaths: string[];
  eliminated: string | null;
  anointed: string[];
  candidates: string[];
  insights: S["PrivateInsightResponse"][];
  blocked: string[];
};

/**
 * The result of the last closed step, derived from the game log alone (so a reload or a phone lock loses nothing).
 * Null when no step is closed yet (first night). Insights and blocked are only filled after a night, and are the viewer's own:
 * the caller passes the insights it got from the server.
 */
export function stepResult(status: Status, players: Player[], logs: Log[], insights: Insights | null): StepResult | null {
  const steps = buildReplay(logs, players, status.round);
  const now = status.round * 10 + rank(status.subphase);
  const position = (s: ReplayStep) => s.round * 10 + rank(s.subphase);
  const closed = status.winner !== null ? steps.at(-1) : steps.filter((s) => position(s) < now).at(-1);
  if (!closed) return null;
  const closedIndex = steps.indexOf(closed);
  // the step the game is in now: its deaths and anointings are already part of the summary
  const openIndex = steps.findIndex((s) => position(s) === now);
  const open = openIndex !== -1 && openIndex !== closedIndex ? steps[openIndex] : null;
  const parts = open ? [closed, open] : [closed];

  const deaths = [...new Set(parts.flatMap((s) => s.deaths))];
  // the stake: a death of EXTRA that no EXTRA plague or revenge of its round caused
  const stakeDeath = deaths.find((name) => {
    const p = players.find((q) => q.username === name);
    return p?.deathSubphase === "EXTRA" && !logs.some((l) => l.round === p.deathRound && l.subphase === "EXTRA" && (l.type === "PLAGUE" || l.type === "REVENGE") && l.target === name);
  });
  // else the carpenter, who survives the stake (a LAST_CHANCE row)
  const eliminated = stakeDeath ?? parts.flatMap((s) => s.logs).find((l) => l.type === "LAST_CHANCE")?.actor ?? null;

  const anointed = [...new Set(parts.flatMap((s) => newlyAnointed(players, steps, steps.indexOf(s))))];

  // the ballot: two go on after the vote, one after the first ballot (as PastStep shows it)
  const candidates =
    status.winner === null &&
    closed.round === status.round &&
    (status.subphase === "BALLOT_1" || status.subphase === "BALLOT_2") &&
    (closed.subphase === "VOTE" || closed.subphase === "BALLOT_1")
      ? ballotCandidates(stepCounts(closed.logs), closed.subphase === "VOTE" ? 2 : 1)
      : [];

  const night = closed.subphase === "NIGHT";
  return {
    round: closed.round,
    subphase: closed.subphase,
    winner: status.winner,
    deaths,
    eliminated,
    anointed,
    candidates,
    insights: night ? (insights?.insights.filter((i) => i.round === closed.round) ?? []) : [],
    blocked: night ? (insights?.blocked.filter((b) => b.round === closed.round).map((b) => b.player) ?? []) : [],
  };
}
