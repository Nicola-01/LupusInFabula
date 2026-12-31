import { describe, expect, it } from "vitest";
import type { Option, Options, Picks } from "./playState";
import {
  hasSendableEntry,
  initialPicks,
  initialVotes,
  isReady,
  nextPendingIndex,
  onlyMyVote,
  alreadyConfirmed,
  pendingArrows,
  pickArrows,
  playBody,
  plagueBody,
  plagueTargets,
  tapForEntry,
  tapForVote,
  voteArrows,
  voteBody,
  voteCounts,
  votesReady,
} from "./playState";

const maul: Option = { type: "MAUL", actors: ["anna", "bob"], targets: ["carl", "dina"], collective: false, required: true };
const look: Option = { type: "LOOK", actors: ["eva"], targets: ["carl"], collective: false, required: false };
const sleep: Option = { type: "SLEEP", actors: ["fra"], targets: [], collective: false, required: true };
const plague: Option = { type: "PLAGUE", actors: ["gio"], targets: ["carl"], collective: false, required: false };
const voteOpt: Option = { type: "VOTE", actors: ["anna", "eva"], targets: ["carl", "dina"], collective: false, required: true };

const night = (actions: Option[]): Options => ({
  round: 1,
  phase: "NIGHT",
  subphase: "NIGHT",
  actions,
  pack: [],
  pending: [],
  plagueReports: [],
});
const vote = (actions: Option[]): Options => ({ ...night(actions), phase: "DAY", subphase: "VOTE" });

describe("initialPicks / initialVotes", () => {
  it("keys action entries by index, auto-selects single actors, skips VOTE (and PLAGUE by day)", () => {
    const o = night([maul, look, sleep, plague]);
    expect(initialPicks(o)).toEqual({
      0: { actor: null, target: null, skip: false },
      1: { actor: "eva", target: null, skip: false },
      2: { actor: "fra", target: null, skip: false },
      3: { actor: "gio", target: null, skip: false },
    });
    expect(initialPicks({ ...o, subphase: "VOTE" })).toEqual({
      0: { actor: null, target: null, skip: false },
      1: { actor: "eva", target: null, skip: false },
      2: { actor: "fra", target: null, skip: false },
    });
  });

  it("starts every voter at null", () => {
    expect(initialVotes(vote([voteOpt]))).toEqual({ anna: null, eva: null });
    expect(initialVotes(vote([]))).toEqual({});
  });

  it("keeps the drafted votes that are still valid: voter and target both in the VOTE entry", () => {
    const o = vote([{ type: "VOTE", actors: ["a", "b", "c"], targets: ["a", "b"], collective: false, required: true }]);
    expect(initialVotes(o, { a: "b", b: "dead", dead: "a" })).toEqual({ a: "b", b: null, c: null });
  });
});

describe("onlyMyVote", () => {
  it("keeps only my own voter in the VOTE entry and leaves the other entries alone", () => {
    const o = night([
      { type: "VOTE", actors: ["a", "b", "c"], targets: ["x"], collective: false, required: true },
      { type: "MAUL", actors: ["a", "b"], targets: ["x"], collective: false, required: true },
    ]);
    const r = onlyMyVote(o, "b");
    expect(r.actions[0].actors).toEqual(["b"]);
    expect(r.actions[1].actors).toEqual(["a", "b"]);
  });
});

describe("tapForEntry", () => {
  it("sets the target, a second tap clears it, invalid names are ignored", () => {
    const o = night([maul]);
    const p1 = tapForEntry(o, initialPicks(o), 0, "carl");
    expect(p1[0].target).toBe("carl");
    expect(tapForEntry(o, p1, 0, "carl")[0].target).toBeNull();
    expect(tapForEntry(o, p1, 0, "zed")).toBe(p1);
  });

  it("tapping an actor picks it as the entry's actor", () => {
    const o = night([maul]);
    const p1 = tapForEntry(o, initialPicks(o), 0, "anna");
    expect(p1[0].actor).toBe("anna");
    expect(p1[0].target).toBeNull();
    const p2 = tapForEntry(o, p1, 0, "bob");
    expect(p2[0].actor).toBe("bob");
    expect(tapForEntry(o, p2, 0, "bob")).toBe(p2);
  });

  it("tapping a target un-skips the entry", () => {
    const o = night([look]);
    const picks = { 0: { actor: "eva", target: null, skip: true } };
    expect(tapForEntry(o, picks, 0, "carl")[0]).toEqual({ actor: "eva", target: "carl", skip: false });
  });
});

describe("tapForVote", () => {
  const votes = { anna: null, eva: null };
  const entry = voteOpt;

  it("selects a voter, then a target casts the vote and deselects", () => {
    const sel = tapForVote(votes, null, "anna", entry);
    expect(sel).toEqual({ votes, voter: "anna" });
    const cast = tapForVote(sel.votes, sel.voter, "carl", entry);
    expect(cast).toEqual({ votes: { anna: "carl", eva: null }, voter: null });
  });

  it("tapping the same vote again clears it", () => {
    const r = tapForVote({ anna: "carl", eva: null }, "anna", "carl", entry);
    expect(r.votes.anna).toBeNull();
  });

  it("tapping the selected voter deselects; a non-voter is not selected", () => {
    expect(tapForVote(votes, "anna", "anna", entry).voter).toBeNull();
    expect(tapForVote(votes, null, "carl", entry).voter).toBeNull();
  });

  it("tapping another voter moves the selection; anything else keeps it", () => {
    const r = tapForVote(votes, "anna", "eva", entry);
    expect(r).toEqual({ votes, voter: "eva" });
    expect(tapForVote(votes, "anna", "zed", entry)).toEqual({ votes, voter: "anna" });
  });
});

describe("bodies", () => {
  it("playBody omits skipped and incomplete optional entries, no target when none exists", () => {
    const o = night([maul, look, sleep]);
    const picks = {
      0: { actor: "bob", target: "carl", skip: false },
      1: { actor: "eva", target: null, skip: true },
      2: { actor: "fra", target: null, skip: false },
    };
    expect(playBody(o, picks)).toEqual({
      actions: [
        { actor: "bob", type: "MAUL", target: "carl" },
        { actor: "fra", type: "SLEEP" },
      ],
    });
  });

  it("voteBody lists the cast votes", () => {
    expect(voteBody({ anna: "carl", eva: null })).toEqual({ votes: [{ voter: "anna", target: "carl" }] });
  });

  it("plagueBody sends one action", () => {
    expect(plagueBody(plague, "gio", "carl")).toEqual({
      actions: [{ actor: "gio", type: "PLAGUE", target: "carl" }],
    });
  });
});

describe("readiness and navigation", () => {
  it("isReady needs every required entry, not the optional ones", () => {
    const o = night([maul, look]);
    expect(isReady(o, initialPicks(o))).toBe(false);
    const picks = tapForEntry(o, { ...initialPicks(o), 0: { actor: "anna", target: null, skip: false } }, 0, "carl");
    expect(isReady(o, picks)).toBe(true);
  });

  it("nextPendingIndex skips done, skipped and non-action entries and wraps", () => {
    const o = { ...night([maul, look, plague, sleep]), subphase: "VOTE" as const };
    expect(nextPendingIndex(o, initialPicks(o), 0)).toBe(0);
    const picks = { ...initialPicks(o), 0: { actor: "anna", target: "carl", skip: false } };
    expect(nextPendingIndex(o, picks, 0)).toBe(1);
    const skipped = { ...picks, 1: { actor: "eva", target: null, skip: true } };
    expect(nextPendingIndex(o, skipped, 1)).toBeNull();
  });

  it("votesReady needs at least one voter, all cast", () => {
    expect(votesReady({})).toBe(false);
    expect(votesReady({ anna: "carl", eva: null })).toBe(false);
    expect(votesReady({ anna: "carl", eva: "dina" })).toBe(true);
  });
});

describe("arrows and counts", () => {
  it("draws votes and picks, counts votes per target", () => {
    expect(voteArrows({ anna: "carl", eva: null })).toEqual([{ from: "anna", to: "carl", tone: "ink" }]);
    expect(voteCounts({ anna: "carl", eva: "carl", fra: null })).toEqual({ carl: 2 });
    const o = night([maul]);
    const picks = tapForEntry(o, initialPicks(o), 0, "dina");
    expect(pickArrows(o, picks)).toEqual([]);
    const withActor = { 0: { actor: "anna", target: "dina", skip: false } };
    expect(pickArrows(o, withActor)).toEqual([{ from: "anna", to: "dina", tone: "evil" }]);
  });

  it("pendingArrows shows the others' confirmations that have a target, not mine, not SLEEP", () => {
    const o: Options = {
      ...night([maul]),
      pending: [
        { sender: "a", actor: "a", type: "MAUL", target: "x" },
        { sender: "me", actor: "a", type: "MAUL", target: "y" },
        { sender: "b", actor: "b", type: "SLEEP", target: null },
      ],
    };
    expect(pendingArrows(o, "me")).toEqual([{ from: "a", to: "x", tone: "evil", faint: true }]);
  });

  it("alreadyConfirmed: your vote is in the live votes, or your night action is not the pack's attack", () => {
    const v = vote([voteOpt]);
    expect(alreadyConfirmed(v, { me: "x" }, "me")).toBe(true);
    expect(alreadyConfirmed(v, {}, "me")).toBe(false);
    const n: Options = { ...night([sleep]), pending: [{ sender: "me", actor: "me", type: "SLEEP", target: null }] };
    expect(alreadyConfirmed(n, {}, "me")).toBe(true);
    const m: Options = { ...night([maul]), pending: [{ sender: "me", actor: "me", type: "MAUL", target: "x" }] };
    expect(alreadyConfirmed(m, {}, "me")).toBe(false);
    expect(alreadyConfirmed(v, { me: "x" }, undefined)).toBe(false);
  });
});

describe("collective MAUL and RAGE two targets", () => {
  it("a collective MAUL is pre-filled with the first actor and draws one arrow per actor", () => {
    const o = night([{ type: "MAUL", actors: ["anna", "bob"], targets: ["carl"], collective: true, required: true }]);
    const p = initialPicks(o);
    expect(p[0].actor).toBe("anna");
    expect(tapForEntry(o, p, 0, "bob")).toBe(p);
    const q = tapForEntry(o, p, 0, "carl");
    expect(pickArrows(o, q)).toEqual([
      { from: "anna", to: "carl", tone: "evil" },
      { from: "bob", to: "carl", tone: "evil" },
    ]);
    expect(playBody(o, q)).toEqual({ actions: [{ actor: "anna", type: "MAUL", target: "carl" }] });
  });

  it("RAGE takes two different targets and sends two rows; done only with two", () => {
    const rage: Option = { type: "RAGE", actors: ["hal"], targets: ["carl", "dina", "eva"], collective: false, required: true };
    const o = night([rage]);
    let p = initialPicks(o);
    p = tapForEntry(o, p, 0, "carl");
    expect(isReady(o, p)).toBe(false);
    expect(playBody(o, p)).toEqual({ actions: [] });
    p = tapForEntry(o, p, 0, "dina");
    expect(isReady(o, p)).toBe(true);
    expect(playBody(o, p)).toEqual({
      actions: [
        { actor: "hal", type: "RAGE", target: "carl" },
        { actor: "hal", type: "RAGE", target: "dina" },
      ],
    });
    p = tapForEntry(o, p, 0, "carl");
    expect(p[0].target).toBe("dina");
    expect(p[0].target2).toBeNull();
  });
});

describe("pendingArrows of a pack choice", () => {
  it("starts from the member who confirmed, not from the designated wolf", () => {
    const o = night([maul]);
    o.pending = [{ sender: "bob", actor: "anna", type: "MAUL", target: "dina" }];
    expect(pendingArrows(o, "me")).toEqual([{ from: "bob", to: "dina", tone: "evil", faint: true }]);
  });
});

describe("plague and sheriff", () => {
  const plagueNight: Option = { type: "PLAGUE", actors: ["gio"], targets: ["carl", "gio"], collective: false, required: true };
  const shot: Option = { type: "SHOT", actors: ["sam"], targets: ["carl"], collective: false, required: false };

  it("at night the spreader anoints by tap, and the row goes in the body", () => {
    const o = night([plagueNight]);
    let p = initialPicks(o);
    expect(isReady(o, p)).toBe(false);
    p = tapForEntry(o, p, 0, "carl");
    expect(isReady(o, p)).toBe(true);
    expect(playBody(o, p)).toEqual({ actions: [{ actor: "gio", type: "PLAGUE", target: "carl" }] });
  });

  it("by day the plague is not an action entry: no pick, no row, nothing to send", () => {
    const o = vote([plagueNight]);
    expect(initialPicks(o)).toEqual({});
    expect(playBody(o, initialPicks(o))).toEqual({ actions: [] });
    expect(hasSendableEntry(o)).toBe(false);
  });

  it("MASTER_FREE: a sheriff who does not shoot (or skips) still sends SHOT without a target; the master omits it", () => {
    const o = night([shot]);
    const p = initialPicks(o);
    expect(playBody(o, p, true)).toEqual({ actions: [{ actor: "sam", type: "SHOT" }] });
    expect(playBody(o, p)).toEqual({ actions: [] });
    const skipped: Picks = { 0: { ...p[0], skip: true } };
    expect(playBody(o, skipped, true)).toEqual({ actions: [{ actor: "sam", type: "SHOT" }] });
    const shooting = tapForEntry(o, p, 0, "carl");
    expect(playBody(o, shooting, true)).toEqual({ actions: [{ actor: "sam", type: "SHOT", target: "carl" }] });
  });

  it("nothing to send: no entry at all; SLEEP and an optional REVENGE count", () => {
    expect(hasSendableEntry(night([]))).toBe(false);
    expect(hasSendableEntry(night([sleep]))).toBe(true);
    const revenge: Option = { type: "REVENGE", actors: ["ugo"], targets: ["carl"], collective: false, required: false };
    expect(hasSendableEntry(night([revenge]))).toBe(true);
  });
});

describe("plagueTargets", () => {
  const day = (actions: Option[], extra: Partial<Options> = {}): Options => ({ ...night(actions), phase: "DAY", subphase: "EXTRA", ...extra });
  const dayPlague: Option = { type: "PLAGUE", actors: ["gio"], targets: ["carl"], collective: false, required: false };
  const sent = (p: Partial<Options["pending"][number]>): Options["pending"][number] => ({ actor: "gio", sender: "gio", target: "carl", type: "PLAGUE", ...p });

  it("is empty at night", () => {
    expect(plagueTargets(night([plague]), "gio", true, 5)).toEqual({});
  });

  it("with a master: the spreader's entry, no reports yet, and no count (the master decides at once)", () => {
    expect(plagueTargets(day([dayPlague]), "gio", false, 5)).toEqual({ carl: { index: 0, actor: "gio", reports: 0, needed: null, mine: false } });
  });

  it("MASTER_FREE: the default is a majority of the living, and the actor is me", () => {
    const o = day([{ ...dayPlague, actors: ["gio", "eva"] }]);
    expect(plagueTargets(o, "gio", true, 5)).toEqual({ carl: { index: 0, actor: "gio", reports: 0, needed: 3, mine: false } });
  });

  it("counts from plagueReports", () => {
    const o = day([{ ...dayPlague, actors: ["gio", "eva"] }], { plagueReports: [{ target: "carl", reports: 2, needed: 3 }] });
    expect(plagueTargets(o, "gio", true, 5).carl).toMatchObject({ reports: 2, needed: 3 });
  });

  it("mine: I already sent a report for this target", () => {
    const o = day([{ ...dayPlague, actors: ["gio", "eva"] }], { pending: [sent({})] });
    expect(plagueTargets(o, "gio", true, 5).carl.mine).toBe(true);
    expect(plagueTargets(o, "eva", true, 5).carl.mine).toBe(false); // another spreader has not sent it
  });

  it("MASTER_FREE with no me (not signed in): no targets", () => {
    expect(plagueTargets(day([{ ...dayPlague, actors: ["gio"] }]), undefined, true, 5)).toEqual({});
  });

  it("MASTER_FREE with me not a spreader (dead, or not in the entry): no targets", () => {
    expect(plagueTargets(day([{ ...dayPlague, actors: ["gio"] }]), "anna", true, 5)).toEqual({});
  });

  it("MASTER_FREE: the anointed cannot report himself", () => {
    const o = day([{ ...dayPlague, actors: ["gio", "eva"], targets: ["carl", "gio"] }]);
    expect(Object.keys(plagueTargets(o, "gio", true, 5))).toEqual(["carl"]);
  });
});

