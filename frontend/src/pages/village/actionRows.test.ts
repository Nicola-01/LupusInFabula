import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { actionRows, panelLines, publicRows, type ActionRow } from "./actionRows";

type Log = S["LogEntryResponse"];
type Insights = S["InsightsResponse"];

const log = (round: number, phase: Log["phase"], type: Log["type"], actor: string | null, target: string | null = null, extra: Partial<Log> = {}) =>
  ({ round, phase, subphase: phase === "NIGHT" ? "NIGHT" : "VOTE", type, actor, actors: actor ? [actor] : [], target, blocked: null, seenWolf: null, landedOn: null, outcome: null, seen: null, ...extra }) as Log;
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
      { round: 1, night: true, actors: ["carl"], type: "SHOT", target: "bob", wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null },
      { round: 1, night: true, actors: ["dan"], type: "PROTECT", target: "eve", wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null },
      { round: 1, night: true, actors: ["fay"], type: "BLOCK", target: "gus", wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null },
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
    expect(rows).toEqual([{ round: 2, night: true, actors: ["bob"], type: null, target: null, wolf: null, blocked: true, also: [], landedOn: null, outcome: null, seen: null }]);
  });

  it("does not duplicate a blocked entry when its BLOCK row is visible", () => {
    const rows = actionRows([log(2, "NIGHT", "BLOCK", "anna", "bob")], { insights: [], blocked: [{ player: "bob", round: 2 }] });
    expect(rows.map((r) => r.type)).toEqual(["BLOCK"]);
  });

  it("marks the player's own action as blocked instead of adding a row", () => {
    const rows = actionRows([log(2, "NIGHT", "MAUL", "kevin", "bubis")], { insights: [], blocked: [{ player: "kevin", round: 2 }] });
    expect(rows).toEqual([{ round: 2, night: true, actors: ["kevin"], type: "MAUL", target: "bubis", wolf: null, blocked: true, also: [], landedOn: null, outcome: null, seen: null }]);
  });

  it("a block of round 1 does not mark a round 2 action", () => {
    const rows = actionRows([log(2, "NIGHT", "SHOT", "kevin", "bubis")], { insights: [], blocked: [{ player: "kevin", round: 1 }] });
    expect(rows).toEqual([
      { round: 2, night: true, actors: ["kevin"], type: "SHOT", target: "bubis", wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null },
      { round: 1, night: true, actors: ["kevin"], type: null, target: null, wolf: null, blocked: true, also: [], landedOn: null, outcome: null, seen: null },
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
    expect(rows).toEqual([{ round: 2, night: false, actors: ["anna"], type: "STAKE", target: null, wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null }]);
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
    expect(rows).toEqual([{ round: 1, night: false, actors: ["carp"], type: "LAST_CHANCE", target: null, wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null }]);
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

describe("actionRows private fields", () => {
  it("passes landedOn, outcome and seen of the log to the row", () => {
    const rows = actionRows(
      [log(1, "NIGHT", "VISIT", "ann", "bob", { landedOn: "carl", outcome: "NOBODY_HOME" }), log(1, "NIGHT", "WATCH", "eva", "dan", { seen: ["fay"] })],
      none,
    );
    expect(rows.map((r) => [r.type, r.landedOn, r.outcome, r.seen])).toEqual([
      ["VISIT", "carl", "NOBODY_HOME", null],
      ["WATCH", null, null, ["fay"]],
    ]);
  });

  it("merges two SWAP rows of the same actor into one row with the second target in also", () => {
    const rows = actionRows([log(1, "NIGHT", "SWAP", "ann", "bob"), log(1, "NIGHT", "SWAP", "ann", "carl")], none);
    expect(rows.map((r) => [r.type, r.target, r.also])).toEqual([["SWAP", "bob", ["carl"]]]);
  });

  it("does not merge a SWAP that was redirected", () => {
    const rows = actionRows([log(1, "NIGHT", "SWAP", "ann", "bob", { landedOn: "dan" }), log(1, "NIGHT", "SWAP", "ann", "carl")], none);
    expect(rows.map((r) => [r.target, r.also])).toEqual([
      ["bob", []],
      ["carl", []],
    ]);
  });

  it("STAKE and blocked-only rows have empty private fields", () => {
    const rows = actionRows([], { insights: [], blocked: [{ player: "bob", round: 2 }] }, [dead("anna", 2, "EXTRA")]);
    expect(rows.map((r) => [r.also, r.landedOn, r.outcome, r.seen])).toEqual([
      [[], null, null, null],
      [[], null, null, null],
    ]);
  });
});


describe("publicRows", () => {
  it("keeps the day rows (stake, revenge, plague death) and drops the seer, the maul and the blocked-only row", () => {
    const day = actionRows(
      [log(1, "DAY", "REVENGE", "sam", "bob", { subphase: "EXTRA" }), log(2, "DAY", "PLAGUE", "x", "kim", { subphase: "EXTRA" })],
      none,
      [dead("sam", 1, "EXTRA"), dead("bob", 1, "EXTRA"), dead("kim", 2, "EXTRA")],
    );
    expect(publicRows(day)).toEqual(day);
    expect(publicRows(day).map((r) => r.type)).toEqual(["PLAGUE", "STAKE", "REVENGE"]);
    const night = actionRows(
      [log(1, "NIGHT", "INVESTIGATE", "anna", "bob"), log(2, "NIGHT", "MAUL", "kevin", "bubis")],
      { insights: [], blocked: [{ player: "bob", round: 3 }] },
    );
    expect(publicRows(night)).toEqual([]);
  });

  it("gives the spreader's own night PLAGUE row the same public row as another player reads", () => {
    const own = actionRows([log(1, "NIGHT", "PLAGUE", "x", "kim")], none);
    expect(own[0].actors).toEqual(["x"]);
    const asOthersRead = { ...own[0], actors: [] };
    expect(publicRows(own)).toEqual([asOthersRead]);
    expect(publicRows(own)).toEqual(publicRows([asOthersRead]));
  });

  it("drops a blocked night PLAGUE", () => {
    const rows = actionRows([log(1, "NIGHT", "PLAGUE", "x", "kim")], { insights: [], blocked: [{ player: "x", round: 1 }] });
    expect(rows[0].blocked).toBe(true);
    expect(publicRows(rows)).toEqual([]);
  });

  it("does not mutate the input", () => {
    const rows = actionRows([log(1, "NIGHT", "PLAGUE", "x", "kim"), log(1, "DAY", "PLAGUE", "x", "kim", { subphase: "EXTRA" })], none, [dead("kim", 1, "EXTRA")]);
    const before = structuredClone(rows);
    publicRows(rows);
    expect(rows).toEqual(before);
  });
});

describe("panelLines", () => {
  const row = (extra: Partial<ActionRow>): ActionRow => ({ round: 1, night: false, actors: [], type: null, target: null, wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null, ...extra });
  const anointed = (name: string, extra: Partial<ActionRow> = {}) => row({ type: "ANOINTED", actors: [name], ...extra });
  const dayPlague = (target: string) => row({ type: "PLAGUE", actors: ["x"], target });

  it("merges two adjacent ANOINTED rows", () => {
    const lines = panelLines([anointed("bob"), anointed("dan")]);
    expect(lines.map((l) => [l.event, l.names])).toEqual([["anointed", ["bob", "dan"]]]);
  });

  it("merges two day PLAGUE deaths", () => {
    const lines = panelLines([dayPlague("kim"), dayPlague("bob")]);
    expect(lines.map((l) => [l.event, l.names])).toEqual([["plagued", ["kim", "bob"]]]);
  });

  it("does not merge a plagued row next to an anointed one", () => {
    const lines = panelLines([anointed("bob"), dayPlague("kim")]);
    expect(lines.map((l) => [l.event, l.names])).toEqual([
      ["anointed", ["bob"]],
      ["plagued", ["kim"]],
    ]);
  });

  it("does not merge a blocked row", () => {
    const lines = panelLines([anointed("bob"), anointed("dan", { blocked: true })]);
    expect(lines.map((l) => [l.event, l.names])).toEqual([
      ["anointed", ["bob"]],
      ["anointed", ["dan"]],
    ]);
  });

  it("never merges non-plague rows", () => {
    const stake = (name: string) => row({ type: "STAKE", actors: [name] });
    const lines = panelLines([stake("ann"), stake("bob")]);
    expect(lines.map((l) => [l.event, l.names])).toEqual([
      [null, ["ann"]],
      [null, ["bob"]],
    ]);
  });

  it("does not mutate the input rows", () => {
    const rows = [anointed("bob"), anointed("dan"), dayPlague("kim"), dayPlague("eve")];
    const before = structuredClone(rows);
    panelLines(rows);
    expect(rows).toEqual(before);
  });
});
