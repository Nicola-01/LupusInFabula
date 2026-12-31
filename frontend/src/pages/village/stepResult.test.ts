import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { stepResult, type Snapshot } from "./stepResult";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];
type Log = S["LogEntryResponse"];

const status = (round: number, subphase: Status["subphase"], winner: Status["winner"] = null) =>
  ({ round, phase: subphase === "NIGHT" ? "NIGHT" : "DAY", subphase, winner }) as Status;
const player = (seat: number, username: string, dead = false, deathSubphase: Player["deathSubphase"] = null) =>
  ({ seat, username, dead, deathRound: dead ? 1 : null, deathSubphase, deathPhase: null, role: null }) as unknown as Player;
const log = (round: number, subphase: Log["subphase"], type: Log["type"], actor: string | null, target: string | null = null) =>
  ({ round, subphase, phase: "DAY", type, actor, actors: actor ? [actor] : [], target, blocked: null, seenWolf: null }) as Log;

const snap = (s: Status, players: Player[], logs: Log[] = []): Snapshot => ({ status: s, players, logs });
const alive = [player(1, "anna"), player(2, "bob"), player(3, "carl")];

describe("stepResult", () => {
  it("is null when nothing changed", () => {
    const a = snap(status(1, "VOTE"), alive);
    expect(stepResult(a, snap(status(1, "VOTE"), alive))).toBeNull();
  });

  it("is null when the master rewound (moved backward, no death)", () => {
    expect(stepResult(snap(status(1, "VOTE"), alive), snap(status(1, "NIGHT"), alive))).toBeNull();
  });

  it("reports a forward move with no deaths, round and subphase from the new state", () => {
    const r = stepResult(snap(status(1, "NIGHT"), alive), snap(status(1, "VOTE"), alive));
    expect(r).toEqual({ round: 1, phase: "DAY", subphase: "VOTE", winner: null, deaths: [], anointed: [], eliminated: null, candidates: [], insights: [], toldBlocked: [] });
  });

  it("anointed: the newly anointed, in seat order; one already anointed before is not new", () => {
    const before = [{ ...player(1, "anna"), anointed: true }, player(2, "bob"), player(3, "carl")];
    const after = [{ ...player(3, "carl"), anointed: true }, { ...player(1, "anna"), anointed: true }, { ...player(2, "bob"), anointed: true }];
    const r = stepResult(snap(status(1, "NIGHT"), before), snap(status(2, "VOTE"), after));
    expect(r?.anointed).toEqual(["bob", "carl"]);
  });

  it("the deaths are the new dead, in seat order", () => {
    const after = [player(1, "anna", true), player(2, "bob"), player(3, "carl", true)];
    const r = stepResult(snap(status(1, "NIGHT"), alive), snap(status(2, "VOTE"), after));
    expect(r?.deaths).toEqual(["anna", "carl"]);
  });

  it("an already dead player is not a new death", () => {
    const dead = [player(1, "anna", true), player(2, "bob"), player(3, "carl")];
    expect(stepResult(snap(status(1, "NIGHT"), dead), snap(status(1, "NIGHT"), dead))).toBeNull();
  });

  it("a winner that appears is reported, even without a move", () => {
    const r = stepResult(snap(status(3, "VOTE"), alive), snap(status(3, "VOTE", "WOLVES"), alive));
    expect(r?.winner).toBe("WOLVES");
  });

  it("eliminated: a new death in EXTRA after a vote", () => {
    const after = [player(1, "anna", true, "EXTRA"), player(2, "bob"), player(3, "carl")];
    const r = stepResult(snap(status(1, "BALLOT_2"), alive), snap(status(1, "EXTRA"), after));
    expect(r?.eliminated).toBe("anna");
  });

  it("eliminated: the carpenter of a new LAST_CHANCE row survives the stake", () => {
    const before = [log(1, "VOTE", "VOTE", "bob", "anna")];
    const after = [...before, log(1, "VOTE", "LAST_CHANCE", "carl", "anna")];
    const r = stepResult(snap(status(1, "VOTE"), alive, before), snap(status(1, "BALLOT_1"), alive, after));
    expect(r?.eliminated).toBe("carl");
  });

  it("eliminated is null outside a vote", () => {
    const after = [player(1, "anna", true, "EXTRA"), player(2, "bob"), player(3, "carl")];
    expect(stepResult(snap(status(1, "NIGHT"), alive), snap(status(1, "EXTRA"), after))?.eliminated).toBeNull();
  });

  it("candidates after the vote: the two most voted, with their ties", () => {
    const logs = [
      log(1, "VOTE", "VOTE", "bob", "carl"),
      log(1, "VOTE", "VOTE", "anna", "carl"),
      log(1, "VOTE", "VOTE", "carl", "bob"),
      log(1, "VOTE", "VOTE", "anna", "bob"),
      log(1, "VOTE", "VOTE", "bob", "anna"),
    ];
    const r = stepResult(snap(status(1, "VOTE"), alive, logs), snap(status(1, "BALLOT_1"), alive, logs));
    expect(r?.candidates).toEqual(["carl", "bob"]);
  });

  it("candidates after the first ballot: one (the most voted)", () => {
    const logs = [log(1, "BALLOT_1", "VOTE", "anna", "carl"), log(1, "BALLOT_1", "VOTE", "bob", "carl"), log(1, "BALLOT_1", "VOTE", "carl", "bob")];
    const r = stepResult(snap(status(1, "BALLOT_1"), alive, logs), snap(status(1, "BALLOT_2"), alive, logs));
    expect(r?.candidates).toEqual(["carl"]);
  });
});
