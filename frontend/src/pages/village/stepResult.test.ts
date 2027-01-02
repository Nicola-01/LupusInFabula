import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { stepResult } from "./stepResult";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];
type Log = S["LogEntryResponse"];
type Insights = S["InsightsResponse"];

const status = (round: number, subphase: Status["subphase"], winner: Status["winner"] = null) =>
  ({ round, phase: subphase === "NIGHT" ? "NIGHT" : "DAY", subphase, winner }) as Status;
const player = (seat: number, username: string, deathRound: number | null = null, deathSubphase: Player["deathSubphase"] = null) =>
  ({ seat, username, dead: deathRound !== null, deathRound, deathSubphase, deathPhase: null, role: null }) as unknown as Player;
const log = (round: number, subphase: Log["subphase"], type: Log["type"], actor: string | null, target: string | null = null) =>
  ({ round, subphase, phase: "DAY", type, actor, actors: actor ? [actor] : [], target, blocked: null, seenWolf: null }) as Log;

const alive = [player(1, "anna"), player(2, "bob"), player(3, "carl")];

describe("stepResult", () => {
  it("is null on the first night", () => {
    expect(stepResult(status(1, "NIGHT"), alive, [], null)).toBeNull();
  });

  it("night: the deaths, the seer's insights and the blocked players of that round only", () => {
    const players = [player(1, "anna", 1, "NIGHT"), player(2, "bob"), player(3, "carl")];
    const insights = {
      insights: [
        { player: "bob", round: 1, target: "anna", type: "INVESTIGATE", wolf: true },
        { player: "bob", round: 2, target: "carl", type: "INVESTIGATE", wolf: false },
      ],
      blocked: [
        { player: "carl", round: 1 },
        { player: "anna", round: 2 },
      ],
    } as Insights;
    const r = stepResult(status(1, "VOTE"), players, [log(1, "NIGHT", "INVESTIGATE", "bob", "anna")], insights);
    expect(r).toEqual({
      round: 1,
      subphase: "NIGHT",
      winner: null,
      deaths: ["anna"],
      eliminated: null,
      anointed: [],
      candidates: [],
      insights: [{ player: "bob", round: 1, target: "anna", type: "INVESTIGATE", wolf: true }],
      blocked: ["carl"],
    });
  });

  it("the vote going to the ballot gives its candidates (the two most voted, with ties)", () => {
    const logs = [
      log(1, "VOTE", "VOTE", "bob", "carl"),
      log(1, "VOTE", "VOTE", "anna", "carl"),
      log(1, "VOTE", "VOTE", "carl", "bob"),
      log(1, "VOTE", "VOTE", "anna", "bob"),
      log(1, "VOTE", "VOTE", "bob", "anna"),
    ];
    const r = stepResult(status(1, "BALLOT_1"), alive, logs, null);
    expect(r?.subphase).toBe("VOTE");
    expect(r?.candidates).toEqual(["carl", "bob"]);
  });

  it("the stake burnt while in EXTRA is in deaths and eliminated", () => {
    const players = [player(1, "anna", 1, "EXTRA"), player(2, "bob"), player(3, "carl")];
    const r = stepResult(status(1, "EXTRA"), players, [log(1, "VOTE", "VOTE", "bob", "anna")], null);
    expect(r?.deaths).toEqual(["anna"]);
    expect(r?.eliminated).toBe("anna");
  });

  it("the carpenter saved by LAST_CHANCE is eliminated but not in deaths", () => {
    const logs = [log(1, "VOTE", "VOTE", "bob", "anna"), log(1, "VOTE", "LAST_CHANCE", "carl", "anna")];
    const r = stepResult(status(1, "BALLOT_1"), alive, logs, null);
    expect(r?.deaths).toEqual([]);
    expect(r?.eliminated).toBe("carl");
  });

  it("a plague or revenge victim in EXTRA is a death, not the stake", () => {
    const players = [player(1, "anna", 1, "EXTRA"), player(2, "bob"), player(3, "carl")];
    const logs = [log(1, "VOTE", "VOTE", "bob", "carl"), log(1, "EXTRA", "PLAGUE", "bob", "anna")];
    const r = stepResult(status(1, "EXTRA"), players, logs, null);
    expect(r?.deaths).toEqual(["anna"]);
    expect(r?.eliminated).toBeNull();
  });

  it("a winner closes the last step of all", () => {
    const logs = [log(1, "NIGHT", "PLAGUE", "bob", "carl"), log(2, "VOTE", "VOTE", "bob", "anna")];
    const r = stepResult(status(3, "VOTE", "WOLVES"), alive, logs, null);
    expect(r?.round).toBe(2);
    expect(r?.subphase).toBe("VOTE");
    expect(r?.winner).toBe("WOLVES");
  });
});
