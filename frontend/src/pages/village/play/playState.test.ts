import { describe, expect, it } from "vitest";
import type { Option, Options } from "./playState";
import {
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
  tapForEntry,
  tapForVote,
  voteArrows,
  voteBody,
  voteCounts,
  votesReady,
} from "./playState";

const maul: Option = { type: "MAUL", actors: ["anna", "bob"], targets: ["carl", "dina"], required: true };
const look: Option = { type: "LOOK", actors: ["eva"], targets: ["carl"], required: false };
const sleep: Option = { type: "SLEEP", actors: ["fra"], targets: [], required: true };
const plague: Option = { type: "PLAGUE", actors: ["gio"], targets: ["carl"], required: false };
const voteOpt: Option = { type: "VOTE", actors: ["anna", "eva"], targets: ["carl", "dina"], required: true };

const night = (actions: Option[]): Options => ({
  round: 1,
  phase: "NIGHT",
  subphase: "NIGHT",
  actions,
  pending: [],
  plagueReports: [],
});
const vote = (actions: Option[]): Options => ({ ...night(actions), phase: "DAY", subphase: "VOTE" });

describe("initialPicks / initialVotes", () => {
  it("keys action entries by index, auto-selects single actors, skips VOTE and PLAGUE", () => {
    const o = night([maul, look, sleep, plague]);
    expect(initialPicks(o)).toEqual({
      0: { actor: null, target: null, skip: false },
      1: { actor: "eva", target: null, skip: false },
      2: { actor: "fra", target: null, skip: false },
    });
  });

  it("starts every voter at null", () => {
    expect(initialVotes(vote([voteOpt]))).toEqual({ anna: null, eva: null });
    expect(initialVotes(vote([]))).toEqual({});
  });
});

describe("onlyMyVote", () => {
  it("keeps only my own voter in the VOTE entry and leaves the other entries alone", () => {
    const o = night([
      { type: "VOTE", actors: ["a", "b", "c"], targets: ["x"], required: true },
      { type: "MAUL", actors: ["a", "b"], targets: ["x"], required: true },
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
    const o = night([maul, look, plague, sleep]);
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
