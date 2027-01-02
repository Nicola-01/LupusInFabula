import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { anointedAt, ballotCandidates, buildReplay, newlyAnointed, plagueVictims, playersAt, stepArrows, stepCounts, tablePhase } from "./buildReplay";

type Log = S["LogEntryResponse"];
type Player = S["GamePlayerResponse"];

const log = (round: number, subphase: Log["subphase"], type: Log["type"], actor: string): Log => ({
  actor,
  actors: [actor],
  blocked: null,
  landedOn: null,
  outcome: null,
  phase: subphase === "NIGHT" ? "NIGHT" : "DAY",
  round,
  seen: null,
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

describe("plagueVictims", () => {
  it("takes the targets of the day PLAGUE rows, not of the night ones", () => {
    const day = { ...log(1, "VOTE", "PLAGUE", "d"), target: "a" };
    const night = { ...log(1, "NIGHT", "PLAGUE", "d"), target: "b" };
    const noTarget = { ...log(1, "VOTE", "PLAGUE", "d"), target: null };
    expect(plagueVictims([day, night, noTarget])).toEqual(new Set(["a"]));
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

  it("draws no arrow for a day plague (a death, not a choice), but keeps the night anointing", () => {
    const night = { ...log(2, "NIGHT", "PLAGUE", "spreader"), target: "ann" };
    const day = { ...log(2, "VOTE", "PLAGUE", "spreader"), target: "ann" };
    const self = { ...log(2, "VOTE", "PLAGUE", "spreader"), target: "spreader" };
    expect(stepArrows([night, day, self])).toEqual([{ from: "spreader", to: "ann", tone: "evil" }]);
  });

  it("draws no arrow for the carpenter's last chance (the target is always himself)", () => {
    expect(stepArrows([{ ...log(1, "EXTRA", "LAST_CHANCE", "carp"), target: "carp" }])).toEqual([]);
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

describe("anointedAt", () => {
  // five seats a..e in a circle; `deaths` maps a username to its death
  const five = (deaths: Record<string, { round: number; subphase: Player["deathSubphase"] }> = {}) =>
    ["a", "b", "c", "d", "e"].map((name, i) => player(i + 1, name, deaths[name]));
  const plague = (round: number, subphase: Log["subphase"], target: string, extra: Partial<Log> = {}): Log => ({ ...log(round, subphase, "PLAGUE", "d"), target, ...extra });

  it("anoints the night target, alive at the end of the night", () => {
    const logs = [plague(1, "NIGHT", "a")];
    const players = five();
    const steps = buildReplay(logs, players);
    expect(anointedAt(players, steps, 0)).toEqual(["a"]);
  });

  it("a blocked night plague anoints nobody", () => {
    const logs = [plague(1, "NIGHT", "a", { blocked: true })];
    const players = five();
    expect(anointedAt(players, buildReplay(logs, players), 0)).toEqual([]);
  });

  it("a night target killed the same night is not anointed", () => {
    const logs = [plague(1, "NIGHT", "a")];
    const players = five({ a: { round: 1, subphase: "NIGHT" } });
    expect(anointedAt(players, buildReplay(logs, players), 0)).toEqual([]);
  });

  it("contagion goes to both neighbours, skipping a dead seat and wrapping around the table", () => {
    // b (seat 2) dies at night; a is anointed, then dies at the vote: e (wrap) and c (past b) are anointed
    const logs = [{ ...log(1, "NIGHT", "MAUL", "d"), target: "b" }, plague(1, "NIGHT", "a"), plague(1, "VOTE", "a")];
    const players = five({ b: { round: 1, subphase: "NIGHT" }, a: { round: 1, subphase: "VOTE" } });
    const steps = buildReplay(logs, players);
    expect(anointedAt(players, steps, 1)).toEqual(["c", "e"]);
  });

  it("two PLAGUE rows in one step chain: the second victim passes the plague on", () => {
    // a anointed at night; at the vote a dies (passes to b and e), then b dies (passes to c; a is dead)
    const logs = [plague(1, "NIGHT", "a"), plague(1, "VOTE", "a"), plague(1, "VOTE", "b")];
    const players = five({ a: { round: 1, subphase: "VOTE" }, b: { round: 1, subphase: "VOTE" } });
    const steps = buildReplay(logs, players);
    expect(anointedAt(players, steps, 1)).toEqual(["c", "e"]);
  });

  it("an EXTRA stake victim is not a neighbour of the EXTRA plague", () => {
    // b is voted out in EXTRA; a (anointed) dies to an EXTRA plague: the plague passes to c and e, not to b
    const logs = [plague(1, "NIGHT", "a"), plague(1, "EXTRA", "a")];
    const players = five({ a: { round: 1, subphase: "EXTRA" }, b: { round: 1, subphase: "EXTRA" } });
    const steps = buildReplay(logs, players);
    expect(anointedAt(players, steps, 1)).toEqual(["c", "e"]);
  });

  it("a new round starts clean", () => {
    const logs = [plague(1, "NIGHT", "a"), log(2, "NIGHT", "SLEEP", "c")];
    const players = five();
    const steps = buildReplay(logs, players);
    expect(anointedAt(players, steps, 0)).toEqual(["a"]);
    expect(anointedAt(players, steps, 1)).toEqual([]);
  });
});

describe("newlyAnointed", () => {
  it("excludes the ones already anointed in the previous step", () => {
    const logs = [
      { ...log(1, "NIGHT", "PLAGUE", "d"), target: "a" },
      log(1, "VOTE", "VOTE", "c"),
      { ...log(1, "BALLOT_1", "PLAGUE", "d"), target: "a" },
    ];
    const players = [1, 2, 3, 4, 5].map((seat, i) => player(seat, "abcde"[i], seat === 1 ? { round: 1, subphase: "BALLOT_1" } : undefined));
    const steps = buildReplay(logs, players);
    expect(newlyAnointed(players, steps, 1)).toEqual([]);
    expect(newlyAnointed(players, steps, 2)).toEqual(["b", "e"]);
  });
});

describe("playersAt anointed", () => {
  it("sets anointed on every player", () => {
    const logs = [{ ...log(1, "NIGHT", "PLAGUE", "d"), target: "b" }];
    const players = [1, 2, 3].map((seat) => player(seat, "abc"[seat - 1]));
    const steps = buildReplay(logs, players);
    expect(playersAt(players, steps, 0).map((p) => p.anointed)).toEqual([false, true, false]);
  });
});
