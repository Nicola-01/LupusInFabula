import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { actionRows } from "./actionRows";

type Log = S["LogEntryResponse"];
type Insights = S["InsightsResponse"];

const log = (round: number, phase: Log["phase"], type: Log["type"], actor: string | null, target: string | null = null, extra: Partial<Log> = {}) =>
  ({ round, phase, subphase: phase === "NIGHT" ? "NIGHT" : "VOTE", type, actor, actors: actor ? [actor] : [], target, blocked: null, seenWolf: null, ...extra }) as Log;
const none: Insights = { insights: [], blocked: [] };
const dead = (username: string, deathRound: number, deathSubphase: Log["subphase"]) =>
  ({ username, deathRound, deathSubphase }) as unknown as S["GamePlayerResponse"];

describe("actionRows", () => {
  it("leaves votes out", () => {
    const rows = actionRows([log(1, "DAY", "VOTE", "anna", "bob"), log(1, "NIGHT", "SHOT", "carl", "bob")], none);
    expect(rows.map((r) => r.type)).toEqual(["SHOT"]);
  });

  it("keeps SHOT, PROTECT and BLOCK with actor and target", () => {
    const rows = actionRows([log(1, "NIGHT", "SHOT", "carl", "bob"), log(1, "NIGHT", "PROTECT", "dan", "eve"), log(1, "NIGHT", "BLOCK", "fay", "gus")], none);
    expect(rows).toEqual([
      { round: 1, night: true, actors: ["carl"], type: "SHOT", target: "bob", wolf: null, blocked: false },
      { round: 1, night: true, actors: ["dan"], type: "PROTECT", target: "eve", wolf: null, blocked: false },
      { round: 1, night: true, actors: ["fay"], type: "BLOCK", target: "gus", wolf: null, blocked: false },
    ]);
  });

  it("merges the insight answer when the log has no seenWolf", () => {
    const insights: Insights = { insights: [{ player: "anna", round: 1, target: "bob", type: "INVESTIGATE", wolf: true }], blocked: [] };
    const rows = actionRows([log(1, "NIGHT", "INVESTIGATE", "anna", "bob")], insights);
    expect(rows[0].wolf).toBe(true);
  });

  it("keeps the seenWolf of the log over the insight", () => {
    const insights: Insights = { insights: [{ player: "anna", round: 1, target: "bob", type: "INVESTIGATE", wolf: true }], blocked: [] };
    const rows = actionRows([log(1, "NIGHT", "INVESTIGATE", "anna", "bob", { seenWolf: false })], insights);
    expect(rows[0].wolf).toBe(false);
  });

  it("adds a blocked entry when no BLOCK row is visible", () => {
    const rows = actionRows([], { insights: [], blocked: [{ player: "bob", round: 2 }] });
    expect(rows).toEqual([{ round: 2, night: true, actors: ["bob"], type: null, target: null, wolf: null, blocked: true }]);
  });

  it("does not duplicate a blocked entry when its BLOCK row is visible", () => {
    const rows = actionRows([log(2, "NIGHT", "BLOCK", "anna", "bob")], { insights: [], blocked: [{ player: "bob", round: 2 }] });
    expect(rows.map((r) => r.type)).toEqual(["BLOCK"]);
  });

  it("marks the player's own action as blocked instead of adding a row", () => {
    const rows = actionRows([log(2, "NIGHT", "MAUL", "kevin", "bubis")], { insights: [], blocked: [{ player: "kevin", round: 2 }] });
    expect(rows).toEqual([{ round: 2, night: true, actors: ["kevin"], type: "MAUL", target: "bubis", wolf: null, blocked: true }]);
  });

  it("a block of round 1 does not mark a round 2 action", () => {
    const rows = actionRows([log(2, "NIGHT", "SHOT", "kevin", "bubis")], { insights: [], blocked: [{ player: "kevin", round: 1 }] });
    expect(rows).toEqual([
      { round: 2, night: true, actors: ["kevin"], type: "SHOT", target: "bubis", wolf: null, blocked: false },
      { round: 1, night: true, actors: ["kevin"], type: null, target: null, wolf: null, blocked: true },
    ]);
  });

  it("orders newest phase first (day before night in a round), keeping the log order", () => {
    const rows = actionRows(
      [log(2, "DAY", "SHOT", "a", "b"), log(1, "DAY", "SHOT", "a", "b"), log(2, "NIGHT", "PROTECT", "c", "d"), log(1, "NIGHT", "BLOCK", "e", "f"), log(1, "NIGHT", "SHOT", "g", "h")],
      none,
    );
    expect(rows.map((r) => [r.round, r.night, r.type])).toEqual([
      [2, false, "SHOT"],
      [2, true, "PROTECT"],
      [1, false, "SHOT"],
      [1, true, "BLOCK"],
      [1, true, "SHOT"],
    ]);
  });

  it("a player who died at the stake gets a STAKE row", () => {
    const rows = actionRows([], none, [dead("anna", 2, "EXTRA")]);
    expect(rows).toEqual([{ round: 2, night: false, actors: ["anna"], type: "STAKE", target: null, wolf: null, blocked: false }]);
  });

  it("Sam's STAKE comes before his REVENGE, and the revenge victim gets no STAKE row", () => {
    const rows = actionRows(
      [log(1, "DAY", "REVENGE", "sam", "bob", { subphase: "EXTRA" })],
      none,
      [dead("sam", 1, "EXTRA"), dead("bob", 1, "EXTRA")],
    );
    expect(rows.map((r) => [r.actors[0], r.type])).toEqual([
      ["sam", "STAKE"],
      ["sam", "REVENGE"],
    ]);
  });

  it("a player killed by an EXTRA PLAGUE gets no STAKE row", () => {
    const rows = actionRows([log(1, "DAY", "PLAGUE", "x", "kim", { subphase: "EXTRA" })], none, [dead("kim", 1, "EXTRA")]);
    expect(rows.map((r) => r.type)).toEqual(["PLAGUE"]);
  });

  it("a LAST_CHANCE row has no target and no STAKE row", () => {
    const rows = actionRows([log(1, "DAY", "LAST_CHANCE", "carp", "carp", { subphase: "EXTRA" })], none, []);
    expect(rows).toEqual([{ round: 1, night: false, actors: ["carp"], type: "LAST_CHANCE", target: null, wolf: null, blocked: false }]);
  });

  it("a VOTE-subphase PLAGUE row stays before the STAKE row of the same day", () => {
    const rows = actionRows([log(1, "DAY", "PLAGUE", "x", "kim")], none, [dead("anna", 1, "EXTRA")]);
    expect(rows.map((r) => r.type)).toEqual(["PLAGUE", "STAKE"]);
  });
});

describe("actionRows contagion", () => {
  it("a day PLAGUE with living neighbours gives ANOINTED rows after it", () => {
    // kim was anointed at night and dies at the vote: the plague passes to bob and dan
    const seats = ["ann", "bob", "kim", "dan", "eve"].map(
      (username, i) => ({ seat: i + 1, username, deathRound: username === "kim" ? 1 : null, deathSubphase: username === "kim" ? "VOTE" : null }) as unknown as S["GamePlayerResponse"],
    );
    const rows = actionRows([log(1, "NIGHT", "PLAGUE", "x", "kim"), log(1, "DAY", "PLAGUE", "x", "kim")], none, seats);
    expect(rows.map((r) => [r.type, r.actors[0]])).toEqual([
      ["PLAGUE", "x"],
      ["ANOINTED", "bob"],
      ["ANOINTED", "dan"],
      ["PLAGUE", "x"],
    ]);
  });
});
