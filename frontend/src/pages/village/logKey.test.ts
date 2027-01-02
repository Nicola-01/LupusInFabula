import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { groupVotes, mergePairs } from "./logKey";

type Log = S["LogEntryResponse"];
const log = (type: Log["type"], actor: string | null, target: string | null): Log =>
  ({ round: 1, phase: "DAY", subphase: "VOTE", type, actor, actors: actor ? [actor] : [], target, blocked: null, seenWolf: null, landedOn: null, outcome: null, seen: null }) as Log;

describe("groupVotes", () => {
  it("merges votes on the same target, most voted first, other lines kept in order", () => {
    const grouped = groupVotes([
      log("VOTE", "anna", "carl"),
      log("VOTE", "bob", "carl"),
      log("VOTE", "eva", "dina"),
      log("MAUL", null, "fabio"),
    ]);
    expect(grouped.map((g) => [g.log.target, g.actors])).toEqual([
      ["carl", ["anna", "bob"]],
      ["dina", ["eva"]],
      ["fabio", []],
    ]);
    expect(grouped[2].log.type).toBe("MAUL");
  });
});

describe("mergePairs", () => {
  const row = (log: Log) => ({ log, actors: log.actor ? [log.actor] : [] });
  const swap = (actor: string, target: string, extra: Partial<Log> = {}) => row({ ...log("SWAP", actor, target), subphase: "NIGHT", phase: "NIGHT", ...extra } as Log);

  it("merges two SWAP rows of the same actor, the second target goes to also", () => {
    const merged = mergePairs([swap("ann", "bob"), swap("ann", "carl")]);
    expect(merged.map((r) => [r.log.target, r.also])).toEqual([["bob", ["carl"]]]);
  });

  it("merges two CHARM rows even when other rows sit between them", () => {
    const merged = mergePairs([swap("ann", "bob", { type: "CHARM" }), row(log("SHOT", "eva", "dan")), swap("ann", "carl", { type: "CHARM" })]);
    expect(merged.map((r) => [r.log.type, r.log.target, r.also])).toEqual([
      ["CHARM", "bob", ["carl"]],
      ["SHOT", "dan", []],
    ]);
  });

  it("does not merge a SWAP with a CHARM, or different actors, rounds or subphases", () => {
    const merged = mergePairs([swap("ann", "bob"), swap("ann", "carl", { type: "CHARM" }), swap("eva", "dan"), swap("ann", "fay", { round: 2 }), swap("ann", "gus", { subphase: "BALLOT_1" })]);
    expect(merged.map((r) => r.also)).toEqual([[], [], [], [], []]);
  });

  it("does not merge when the blocked or outcome differ, or a landedOn is set", () => {
    const merged = mergePairs([
      swap("ann", "bob", { blocked: true }),
      swap("ann", "carl"),
      swap("ann", "dan", { outcome: "NOBODY_HOME" }),
      swap("ann", "fay", { landedOn: "gus" }),
    ]);
    expect(merged.map((r) => r.log.target)).toEqual(["bob", "carl", "dan", "fay"]);
    expect(merged.every((r) => r.also.length === 0)).toBe(true);
  });

  it("a third row of the same kind starts a new row", () => {
    const merged = mergePairs([swap("ann", "bob"), swap("ann", "carl"), swap("ann", "dan")]);
    expect(merged.map((r) => [r.log.target, r.also])).toEqual([
      ["bob", ["carl"]],
      ["dan", []],
    ]);
  });
});
