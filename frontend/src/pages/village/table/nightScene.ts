// What the night looks like on the table, from the log rows and marks the viewer may see. Only data decides: nothing is inferred.

import type { S } from "@/api/types";
import { actorsOf } from "@/pages/replay/buildReplay";
import type { Arrow } from "./GameTable";

type Log = S["LogEntryResponse"];
type Mark = S["MarkResponse"];

/** The fields of a log row the scene reads, so unsent choices can be drawn too. */
export type SceneRow = Pick<Log, "type" | "actor" | "actors" | "target"> & Partial<Pick<Log, "blocked" | "landedOn" | "outcome" | "seen">>;
export type NightScene = {
  swap: [string, string] | null;
  away: { username: string; host: string; kind: "visit" | "invite" }[];
  absent: string[]; // found out of home, destination unknown to the viewer
  trails: { from: string; to: string }[]; // footprints of what WATCH/TRACK told
  watched: { username: string; icon: "watch" | "track" }[];
  disguised: string[];
  arrows: Arrow[];
};

const actorOf = (r: SceneRow) => actorsOf(r as Log);
const landed = (r: SceneRow) => r.landedOn ?? r.target;

/** Who moved where: the visitor (VISIT) or the invitee (INVITE, who goes to the host). null when nobody moves. */
function movementOf(r: SceneRow): { username: string; host: string; kind: "visit" | "invite" } | null {
  const [actor] = actorOf(r);
  if (!actor || r.blocked === true) return null;
  if (r.type === "VISIT" && r.target && r.outcome == null) {
    const host = landed(r)!;
    return host === actor ? null : { username: actor, host, kind: "visit" };
  }
  if (r.type === "INVITE" && r.target) {
    const username = landed(r)!;
    return username === actor ? null : { username, host: actor, kind: "invite" };
  }
  return null;
}

/** The two targets of one actor's two SWAP rows, when neither is blocked. */
function swapOf(rows: SceneRow[]): [string, string] | null {
  const byActor = new Map<string, string[]>();
  for (const r of rows) {
    if (r.type !== "SWAP" || !r.target || r.blocked === true) continue;
    const [actor] = actorOf(r);
    byActor.set(actor ?? "", [...(byActor.get(actor ?? "") ?? []), r.target]);
  }
  for (const targets of byActor.values()) if (targets.length === 2) return [targets[0], targets[1]];
  return null;
}

/** The arrow of one row (one per actor), or nothing. */
function arrowsOf(r: SceneRow, away: NightScene["away"], swap: NightScene["swap"]): Arrow[] {
  if (!r.target || r.type === "LAST_CHANCE") return [];
  if (r.type === "SWAP" && swap) return [];
  const mv = movementOf(r);
  if (mv && away.some((a) => a.username === mv.username && a.host === mv.host)) return [];
  const tone: Arrow["tone"] = r.type === "VOTE" ? "ink" : r.type === "CHARM" ? "charm" : "evil";
  const miss = r.outcome === "NOBODY_HOME";
  return actorOf(r).map((from) => ({
    from,
    to: r.target!,
    tone,
    place: r.landedOn != null || miss || undefined,
    miss: miss || undefined,
    faint: r.outcome === "INVITED" || undefined,
    icon: r.outcome === "SCORED" ? "fa-feather-alt" : undefined,
  }));
}

export function nightScene(rows: SceneRow[], invited: { owner: string; target: string }[] = []): NightScene {
  const swap = swapOf(rows);
  // one entry per username; an invite wins over a visit
  const byName = new Map<string, NightScene["away"][number]>();
  const put = (entry: NightScene["away"][number]) => {
    const old = byName.get(entry.username);
    if (!old || (old.kind === "visit" && entry.kind === "invite")) byName.set(entry.username, entry);
  };
  rows.forEach((r) => {
    const mv = movementOf(r);
    if (mv) put(mv);
  });
  invited.forEach(({ owner, target }) => put({ username: target, host: owner, kind: "invite" }));
  const away = [...byName.values()];
  const isAway = (u: string) => byName.has(u);

  const absent = [...new Set(rows.filter((r) => r.outcome === "NOBODY_HOME").map(landed).filter((u): u is string => !!u && !isAway(u)))];

  const trails: NightScene["trails"] = [];
  const watched: NightScene["watched"] = [];
  const disguised = new Set<string>();
  const arrows: Arrow[] = [];
  for (const r of rows) {
    const moved = (from: string, to: string) => byName.get(from)?.host === to;
    if (r.type === "WATCH" && r.seen && r.target) {
      for (const name of r.seen) if (!moved(name, r.target)) trails.push({ from: name, to: r.target });
    }
    if (r.type === "TRACK" && r.seen && r.target) {
      for (const name of r.seen) if (!moved(r.target, name)) trails.push({ from: r.target, to: name });
    }
    if ((r.type === "WATCH" || r.type === "TRACK") && r.target && r.blocked !== true && r.outcome !== "INVITED") {
      if (!watched.some((w) => w.username === r.target)) watched.push({ username: r.target, icon: r.type === "WATCH" ? "watch" : "track" });
    }
    if (r.type === "DISGUISE" && r.blocked !== true && r.outcome == null && landed(r)) disguised.add(landed(r)!);
    arrows.push(...arrowsOf(r, away, swap));
  }
  if (swap) {
    const [a, b] = swap;
    arrows.push({ from: a, to: b, tone: "brass", both: true, place: true, icon: "fa-exchange-alt" });
  }
  return { swap, away, absent, trails, watched, disguised: [...disguised], arrows };
}

/** The marks the table draws on the seats, by username. Marks after `round` are not drawn (replay steps). */
export type SeatMark = { charmed?: boolean; hunted?: boolean; bet?: boolean; points?: { done: number; needed: number } };

export function seatMarks(marks: Mark[], pointsNeeded: number | null, seats: { username: string; dead: boolean; role: string | null }[], round = Infinity): Record<string, SeatMark> {
  const shown = marks.filter((m) => m.round <= round);
  const alive = new Set(seats.filter((s) => !s.dead).map((s) => s.username));
  const out: Record<string, SeatMark> = {};
  const mark = (u: string) => (out[u] ??= {});
  for (const m of shown) {
    if (m.type === "CHARMED" && alive.has(m.target)) mark(m.target).charmed = true;
    if (m.type === "HUNTED") mark(m.target).hunted = true;
    if (m.type === "BET") mark(m.target).bet = true;
  }
  if (pointsNeeded !== null) {
    for (const s of seats) {
      if (s.role !== "VULTURE") continue;
      const done = shown.filter((m) => m.type === "POINT" && m.owner === s.username).length;
      mark(s.username).points = { done, needed: pointsNeeded };
    }
  }
  return out;
}
