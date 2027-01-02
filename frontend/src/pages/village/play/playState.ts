import type { S } from "@/api/types";
import type { Arrow } from "../table/GameTable";
import { isPackAttack } from "./packState";

export type Option = S["ActionOptionResponse"];
export type Options = S["ActionsResponse"];
export type ActionRequest = S["ActionRequest"];
export type PlayRequest = S["PlayRequest"];

/** Draft of one action entry; the key is its index in options.actions. */
export type Pick = { actor: string | null; target: string | null; target2?: string | null; skip: boolean };
export type Picks = Record<number, Pick>;
/** voter -> target, null = not voted yet. */
export type Votes = Record<string, string | null>;

const VOTE_SUBPHASES: string[] = ["VOTE", "BALLOT_1", "BALLOT_2"];

export const isVoteSubphase = (sub: string) => VOTE_SUBPHASES.includes(sub);

/** A decision the player takes in the night/extra form. The vote is not one; the plague is one at night only (by day it is the reporter's own POST). */
export const isActionEntry = (o: Option, subphase: Options["subphase"]) => o.type !== "VOTE" && (o.type !== "PLAGUE" || subphase === "NIGHT");

/** MASTER_FREE: something to send (an action entry, SLEEP and an optional REVENGE included); with none, Confirm stays off. */
export const hasSendableEntry = (options: Options) => options.actions.some((o) => isActionEntry(o, options.subphase));

// a collective MAUL needs no designated wolf: the first actor stands for the whole pack (the server ignores it)
const blankPick = (o: Option): Pick => ({
  actor: o.collective || o.actors.length === 1 ? o.actors[0] : null,
  target: null,
  skip: false,
});

/** Draft of entry i; a missing one is the blank pick. */
export const pickAt = (options: Options, picks: Picks, i: number): Pick =>
  picks[i] ?? blankPick(options.actions[i]);

export function initialPicks(options: Options): Picks {
  const picks: Picks = {};
  options.actions.forEach((o, i) => {
    if (isActionEntry(o, options.subphase)) picks[i] = blankPick(o);
  });
  return picks;
}

/** One vote per voter the server lists, null at first; a vote already `drafted` stays while its target can still be voted. */
export function initialVotes(options: Options, drafted: Votes = {}): Votes {
  const voteEntry = options.actions.find((o) => o.type === "VOTE");
  return Object.fromEntries(
    (voteEntry?.actors ?? []).map((a) => {
      const target = drafted[a] ?? null;
      return [a, target !== null && voteEntry?.targets.includes(target) ? target : null];
    }),
  );
}

/** MASTER_FREE: the server lists every voter in the VOTE entry, but you may only send your own vote. */
export const onlyMyVote = (options: Options, me: string | undefined): Options => ({
  ...options,
  actions: options.actions.map((o) => (o.type === "VOTE" ? { ...o, actors: o.actors.filter((a) => a === me) } : o)),
});

/** The targets chosen, in order (RAGE has two). */
export const targetsOf = (p: Pick) => [p.target, p.target2].filter((t): t is string => !!t);

/** Has an actor, and as many targets as `count` (RAGE and SWAP: two different ones). */
export const entryDone = (o: Option, p: Pick) => p.actor !== null && (o.targets.length === 0 || targetsOf(p).length === o.count);

/** An entry still needs a decision: not chosen, not skipped. */
const isPending = (options: Options, picks: Picks, i: number) => {
  const o = options.actions[i];
  if (!isActionEntry(o, options.subphase)) return false;
  const p = pickAt(options, picks, i);
  return !p.skip && !entryDone(o, p);
};

/** Request rows of an entry (one per target), none when skipped or not fully chosen. */
function toRequests(o: Option, p: Pick, masterFree: boolean): ActionRequest[] {
  if (p.actor === null) return [];
  // MASTER_FREE: a sheriff who does not shoot still sends his SHOT, without a target (the server wants a night action)
  if (masterFree && o.type === "SHOT" && (p.skip || p.target === null)) return [{ actor: p.actor, type: o.type }];
  // MASTER_FREE: the harlot who stays home says so with a VISIT without target
  if (masterFree && o.type === "VISIT" && p.skip) return [{ actor: p.actor, type: o.type }];
  if (p.skip) return [];
  if (o.targets.length === 0) return [{ actor: p.actor, type: o.type }];
  const targets = targetsOf(p);
  return targets.length === o.count ? targets.map((target) => ({ actor: p.actor!, type: o.type, target })) : [];
}

/** Index of the first pending entry at or after `from` (wraps around), null if none. */
export function nextPendingIndex(options: Options, picks: Picks, from: number): number | null {
  const n = options.actions.length;
  for (let step = 0; step < n; step++) {
    const i = (from + step) % n;
    if (isPending(options, picks, i)) return i;
  }
  return null;
}

/** Tap on entry `index`: an actor who is not a target becomes the entry's actor; a target is set, tapping it again clears it. */
export function tapForEntry(options: Options, picks: Picks, index: number, username: string): Picks {
  const o = options.actions[index];
  if (!o || !isActionEntry(o, options.subphase)) return picks;
  const p = pickAt(options, picks, index);
  if (!o.targets.includes(username)) {
    // a collective MAUL has no designated wolf to tap
    if (o.collective || !o.actors.includes(username) || p.actor === username) return picks;
    return { ...picks, [index]: { ...p, actor: username, skip: false } };
  }
  if (o.count === 2) {
    // two different targets: a chosen one is removed, otherwise added (a third replaces the second)
    const chosen = targetsOf(p);
    const next = chosen.includes(username) ? chosen.filter((t) => t !== username) : chosen.length < 2 ? [...chosen, username] : [chosen[0], username];
    return { ...picks, [index]: { ...p, target: next[0] ?? null, target2: next[1] ?? null, skip: false } };
  }
  const target = p.target === username ? null : username;
  return { ...picks, [index]: { ...p, target, skip: false } };
}

/**
 * Two taps per vote: first the voter, then the target. No voter yet: select `username` if it is a voter.
 * Tapping the selected voter again deselects. Otherwise the vote is set (or cleared when repeated) if
 * `username` is a valid target, and the voter is deselected either way.
 */
export function tapForVote(
  votes: Votes,
  voter: string | null,
  username: string,
  voteEntry: Option | undefined,
): { votes: Votes; voter: string | null } {
  if (!voteEntry) return { votes, voter };
  if (voter === null) return { votes, voter: voteEntry.actors.includes(username) ? username : null };
  if (username === voter) return { votes, voter: null };
  // not votable: another voter takes the selection, anything else keeps it
  if (!voteEntry.targets.includes(username)) return { votes, voter: voteEntry.actors.includes(username) ? username : voter };
  const target = votes[voter] === username ? null : username;
  return { votes: { ...votes, [voter]: target }, voter: null };
}

/** Body of a NIGHT/EXTRA POST: skipped and incomplete optional entries are left out. */
export function playBody(options: Options, picks: Picks, masterFree = false): PlayRequest {
  const actions: ActionRequest[] = [];
  options.actions.forEach((o, i) => {
    if (isActionEntry(o, options.subphase)) actions.push(...toRequests(o, pickAt(options, picks, i), masterFree));
  });
  return { actions };
}

/** Body of a VOTE/BALLOT POST; votes not cast yet are left out (the UI only sends when all are cast). */
export function voteBody(votes: Votes): PlayRequest {
  return {
    votes: Object.entries(votes).flatMap(([voter, target]) => (target === null ? [] : [{ voter, target }])),
  };
}

/** Body of a PLAGUE POST: it goes alone, never with votes or other actions. */
export function plagueBody(entry: Option, actor: string, target: string): PlayRequest {
  return { actions: [{ actor, type: entry.type, target }] };
}

/** A day PLAGUE target as a report on the table: the entry it is sent from, the reports so far, the reports needed (null: the master decides), and whether I already sent it. */
export type PlagueTarget = { index: number; actor: string; reports: number; needed: number | null; mine: boolean };

/**
 * By day the plague is reported from the table: the anointed player's mask. MASTER_FREE: you report as yourself (a living spreader),
 * a majority of the living is needed, and nobody reports himself. With a master: the master's entry, who decides at once.
 */
export function plagueTargets(options: Options, me: string | undefined, masterFree: boolean, alive: number): Record<string, PlagueTarget> {
  const out: Record<string, PlagueTarget> = {};
  if (options.subphase === "NIGHT") return out;
  options.actions.forEach((o, index) => {
    if (o.type !== "PLAGUE") return;
    // with several spreaders any of them is accepted, it is the same plague
    const actor = masterFree ? me : o.actors[0];
    if (actor === undefined || (masterFree && !o.actors.includes(actor))) return;
    for (const target of o.targets) {
      if (masterFree && target === actor) continue; // the anointed cannot report himself
      const r = options.plagueReports.find((p) => p.target === target);
      out[target] = {
        index,
        actor,
        reports: r?.reports ?? 0,
        needed: masterFree ? (r?.needed ?? Math.floor(alive / 2) + 1) : null,
        mine: masterFree && options.pending.some((p) => p.type === "PLAGUE" && p.sender === me && p.target === target),
      };
    }
  });
  return out;
}

/** Every required action entry is chosen. MASTER_FREE: a VISIT must be chosen or skipped (staying home is a choice). */
export function isReady(options: Options, picks: Picks, masterFree = false): boolean {
  return options.actions.every((o, i) => {
    if (!isActionEntry(o, options.subphase)) return true;
    const p = pickAt(options, picks, i);
    if (masterFree && o.type === "VISIT") return entryDone(o, p) || p.skip;
    return !o.required || entryDone(o, p);
  });
}

/** Every voter has a target (and there is at least one voter). */
export function votesReady(votes: Votes): boolean {
  const values = Object.values(votes);
  return values.length > 0 && values.every((t) => t !== null);
}

export function voteCounts(votes: Votes): Record<string, number> {
  const counts: Record<string, number> = {};
  for (const target of Object.values(votes)) {
    if (target !== null) counts[target] = (counts[target] ?? 0) + 1;
  }
  return counts;
}

export function voteArrows(votes: Votes): Arrow[] {
  return Object.entries(votes).flatMap(([voter, to]) =>
    to === null ? [] : [{ from: voter, to, tone: "ink" as const }],
  );
}

/** shortcut: every action is drawn "evil" because ActionOptionResponse has no side, upgrade when the table needs good/evil colours. */
export function pickArrows(options: Options, picks: Picks): Arrow[] {
  return options.actions.flatMap((o, i): Arrow[] => {
    if (!isActionEntry(o, options.subphase)) return [];
    const p = pickAt(options, picks, i);
    if (p.skip) return [];
    // a SWAP: one brass arrow between the two players who change places
    if (o.type === "SWAP") {
      const [a, b] = targetsOf(p);
      return a && b ? [{ from: a, to: b, tone: "brass" as const, both: true, place: true, icon: "fa-exchange-alt" }] : [];
    }
    // a collective MAUL: one arrow from each member of the pack
    const froms = o.collective ? o.actors : p.actor ? [p.actor] : [];
    const tone = o.type === "CHARM" ? ("charm" as const) : ("evil" as const);
    return targetsOf(p).flatMap((to) => froms.map((from) => ({ from, to, tone })));
  });
}

/** Entries where the server refuses last night's choice again: the UI says who it is. */
const REPEATABLE_NOW = ["VISIT", "INVITE", "DISGUISE"];

/**
 * The living player `me` chose last night with the first VISIT/INVITE/DISGUISE entry, when that player is no longer a target
 * now (the name to show in the reminder). Null otherwise.
 */
export function yesterdayTarget(options: Options, logs: S["LogEntryResponse"][], me: string | undefined, players: S["GamePlayerResponse"][]): string | null {
  const o = options.actions.find((e) => REPEATABLE_NOW.includes(e.type));
  if (!o || me === undefined) return null;
  const chosen = logs.find(
    (l) =>
      l.round === options.round - 1 &&
      l.type === o.type &&
      l.actor === me &&
      l.target !== null &&
      !o.targets.includes(l.target) &&
      players.some((p) => p.username === l.target && !p.dead),
  );
  return chosen?.target ?? null;
}

/**
 * MASTER_FREE: what the others confirmed that you may see, as faint arrows (the pack's attack is drawn by packArrows).
 * SLEEP and actions without a target are not drawn; your own confirmed rows are not drawn here. A pack choice starts from its sender.
 */
export const pendingArrows = (options: Options, me: string | undefined): Arrow[] =>
  options.pending.flatMap((p) =>
    p.sender === me || p.target === null || p.type === "SLEEP"
      ? []
      : [{ from: isPackAttack(p.type) ? p.sender : p.actor, to: p.target, tone: "evil" as const, faint: true }],
  );

/** MASTER_FREE: you already sent your choice and cannot change it: your vote is among the confirmed ones, or you sent a night action that is not the pack's attack (the pack may change its mind). */
export function alreadyConfirmed(options: Options, live: Votes, me: string | undefined): boolean {
  if (me === undefined) return false;
  if (isVoteSubphase(options.subphase)) return (live[me] ?? null) !== null;
  const mine = options.pending.filter((p) => p.sender === me);
  return mine.length > 0 && !mine.some((p) => isPackAttack(p.type));
}
