import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { ballotCandidates, buildReplay, playersAt, stepArrows, stepCounts, tablePhase } from "./buildReplay";

type Log = S["LogEntryResponse"];
type Player = S["GamePlayerResponse"];

const log = (round: number, subphase: Log["subphase"], type: Log["type"], actor: string): Log => ({
  actor,
  actors: [actor],
  blocked: null,
  phase: subphase === "NIGHT" ? "NIGHT" : "DAY",
  round,
  seenWolf: null,
  subphase,
  target: null,
  type,
});

const player = (seat: number, username: string, death?: { round: number; subphase: Player["deathSubphase"] }): Player => ({
  dead: death !== undefined,
  deathPhase: death ? "DAY" : null,
  deathRound: death?.round ?? null,
  deathSubphase: death?.subphase ?? null,
  role: "FARMER",
  seat,
  username,
  color: null,
  anointed: false,
});

describe("buildReplay", () => {
  it("groups logs by round and subphase, ordered by round then subphase", () => {
    const logs = [
      log(2, "VOTE", "VOTE", "a"),
      log(1, "NIGHT", "MAUL", "b"),
      log(1, "VOTE", "VOTE", "c"),
      log(1, "NIGHT", "INVESTIGATE", "d"),
    ];
    const steps = buildReplay(logs, []);
    expect(steps.map((s) => [s.round, s.subphase])).toEqual([
      [1, "NIGHT"],
      [1, "VOTE"],
      [2, "VOTE"],
    ]);
    // original order kept inside a step
    expect(steps[0].logs.map((l) => l.actor)).toEqual(["b", "d"]);
    expect(steps[0].deaths).toEqual([]);
  });

  it("creates a step for an EXTRA death without logs, after BALLOT_1 of that round", () => {
    const logs = [log(3, "VOTE", "VOTE", "a"), log(3, "BALLOT_1", "VOTE", "b"), log(4, "NIGHT", "MAUL", "c")];
    const players = [player(1, "x", { round: 3, subphase: "EXTRA" })];
    const steps = buildReplay(logs, players);
    expect(steps.map((s) => [s.round, s.subphase])).toEqual([
      [3, "VOTE"],
      [3, "BALLOT_1"],
      [3, "EXTRA"],
      [4, "NIGHT"],
    ]);
    expect(steps[2]).toEqual({ round: 3, subphase: "EXTRA", logs: [], deaths: ["x"] });
  });

  it("puts a night death in the NIGHT step", () => {
    const logs = [log(1, "NIGHT", "MAUL", "wolf")];
    const players = [player(2, "victim", { round: 1, subphase: "NIGHT" })];
    const steps = buildReplay(logs, players);
    expect(steps).toHaveLength(1);
    expect(steps[0].subphase).toBe("NIGHT");
    expect(steps[0].deaths).toEqual(["victim"]);
    expect(steps[0].logs).toHaveLength(1);
  });

  it("sorts the deaths of a step by seat", () => {
    const players = [
      player(3, "c", { round: 1, subphase: "VOTE" }),
      player(1, "a", { round: 1, subphase: "VOTE" }),
    ];
    expect(buildReplay([], players)[0].deaths).toEqual(["a", "c"]);
  });

  it("returns [] for empty input", () => {
    expect(buildReplay([], [])).toEqual([]);
  });

  it("adds an empty VOTE step for a skipped day of a past round", () => {
    const logs = [log(1, "NIGHT", "SLEEP", "a"), log(1, "NIGHT", "MAUL", "b"), log(2, "NIGHT", "SLEEP", "c")];
    const steps = buildReplay(logs, [], 2);
    expect(steps.map((s) => [s.round, s.subphase])).toEqual([
      [1, "NIGHT"],
      [1, "VOTE"],
      [2, "NIGHT"],
    ]);
    expect(steps[1]).toEqual({ round: 1, subphase: "VOTE", logs: [], deaths: [] });
  });

  it("adds the skipped VOTE step when only the first night is recorded", () => {
    const logs = [log(1, "NIGHT", "SLEEP", "a")];
    const steps = buildReplay(logs, [], 2);
    expect(steps.map((s) => [s.round, s.subphase])).toEqual([
      [1, "NIGHT"],
      [1, "VOTE"],
    ]);
  });

  it("does not duplicate a recorded VOTE step of a past round", () => {
    const logs = [log(1, "VOTE", "VOTE", "a")];
    const steps = buildReplay(logs, [], 2);
    expect(steps.map((s) => [s.round, s.subphase])).toEqual([[1, "VOTE"]]);
    expect(steps[0].logs).toHaveLength(1);
  });

  it("adds no VOTE step in the first round", () => {
    const logs = [log(1, "NIGHT", "SLEEP", "a")];
    const steps = buildReplay(logs, [], 1);
    expect(steps.map((s) => [s.round, s.subphase])).toEqual([[1, "NIGHT"]]);
  });
});

describe("tablePhase", () => {
  it("is night only for the night subphase", () => {
    expect(tablePhase("NIGHT")).toBe("NIGHT");
    expect(tablePhase("VOTE")).toBe("DAY");
    expect(tablePhase("BALLOT_1")).toBe("DAY");
    expect(tablePhase("EXTRA")).toBe("DAY");
  });
});

describe("stepArrows", () => {
  it("draws votes as ink arrows and other actions as evil arrows", () => {
    const vote = { ...log(1, "VOTE", "VOTE", "ann"), target: "bob" };
    const maul = { ...log(1, "NIGHT", "MAUL", "wolf"), target: "carl" };
    expect(stepArrows([vote, maul])).toEqual([
      { from: "ann", to: "bob", tone: "ink" },
      { from: "wolf", to: "carl", tone: "evil" },
    ]);
  });

  it("skips rows without an actor or a target", () => {
    const noTarget = log(1, "NIGHT", "SLEEP", "ann");
    const noActor = { ...log(1, "NIGHT", "MAUL", "x"), actor: null, actors: [], target: "bob" };
    expect(stepArrows([noTarget, noActor])).toEqual([]);
  });
});

describe("playersAt", () => {
  it("undoes a death that happens after the step", () => {
    const logs = [log(1, "NIGHT", "SLEEP", "a"), log(1, "VOTE", "VOTE", "b")];
    const players = [player(1, "x", { round: 1, subphase: "VOTE" })];
    const steps = buildReplay(logs, players);
    expect(playersAt(players, steps, 0)[0].dead).toBe(false);
    expect(playersAt(players, steps, 1)[0].dead).toBe(true);
  });
});

describe("stepCounts", () => {
  it("counts the votes received per target", () => {
    const logs = [
      { ...log(1, "VOTE", "VOTE", "a"), target: "b" },
      { ...log(1, "VOTE", "VOTE", "c"), target: "b" },
      { ...log(1, "NIGHT", "MAUL", "wolf"), target: "b" },
    ];
    expect(stepCounts(logs)).toEqual({ b: 2 });
  });
});

describe("ballotCandidates", () => {
  it("takes the two most voted", () => {
    expect(ballotCandidates({ a: 5, b: 3, c: 1 }).sort()).toEqual(["a", "b"]);
  });

  it("takes everyone tied with the second", () => {
    expect(ballotCandidates({ a: 5, b: 3, c: 3, d: 1 }).sort()).toEqual(["a", "b", "c"]);
  });

  it("takes everyone tied at the top", () => {
    expect(ballotCandidates({ a: 4, b: 4, c: 4 }).sort()).toEqual(["a", "b", "c"]);
  });

  it("takes the only voted player", () => {
    expect(ballotCandidates({ a: 2 })).toEqual(["a"]);
  });

  it("returns [] with no votes", () => {
    expect(ballotCandidates({})).toEqual([]);
  });

  it("with places 1 takes only the most voted", () => {
    expect(ballotCandidates({ a: 5, b: 3 }, 1)).toEqual(["a"]);
  });

  it("with places 1 takes everyone tied at the top", () => {
    expect(ballotCandidates({ a: 4, b: 4, c: 1 }, 1).sort()).toEqual(["a", "b"]);
  });
});
