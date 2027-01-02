import { describe, expect, it } from "vitest";
import { instruction, type InstructionInput } from "./instruction";

const base: InstructionInput = {
  dead: false,
  night: true,
  hidden: false,
  isVote: false,
  canVote: false,
  confirmed: false,
  pack: null,
  hasActions: true,
  plagueReport: false,
  activeType: null,
};
const pack = (p: Partial<NonNullable<InstructionInput["pack"]>>): InstructionInput => ({
  ...base,
  pack: { step: "agreed", missing: [], targets: ["carl"], double: false, isLead: true, lead: "anna", waiting: [], ...p },
});

describe("instruction", () => {
  it("dead players: at night they wait; by day they follow the living lines (VOTE, EXTRA revenge)", () => {
    expect(instruction({ ...base, dead: true, hidden: true })).toMatchObject({ key: "instruction.deadNight" });
    expect(instruction({ ...base, dead: true, night: false, isVote: true, canVote: true })).toMatchObject({ key: "instruction.vote" });
    expect(instruction({ ...base, dead: true, night: false, isVote: true, canVote: true, confirmed: true })).toMatchObject({ key: "instruction.voted" });
    expect(instruction({ ...base, dead: true, night: false, isVote: true, canVote: false })).toMatchObject({ key: "instruction.cantVote" });
    expect(instruction({ ...base, dead: true, night: false, hasActions: true, activeType: "REVENGE" })).toMatchObject({ key: "instruction.act.REVENGE" });
    expect(instruction({ ...base, dead: true, night: false, hasActions: false })).toMatchObject({ key: "instruction.waitOthers" });
  });

  it("a face-down card gives the same line to everybody alive", () => {
    expect(instruction({ ...base, hidden: true, activeType: "INVESTIGATE" })).toMatchObject({ key: "instruction.flip" });
  });

  it("votes: cannot vote, to vote, voted", () => {
    expect(instruction({ ...base, isVote: true, night: false })).toMatchObject({ key: "instruction.cantVote" });
    expect(instruction({ ...base, isVote: true, night: false, canVote: true })).toMatchObject({ key: "instruction.vote" });
    expect(instruction({ ...base, isVote: true, night: false, canVote: true, confirmed: true })).toMatchObject({ key: "instruction.voted" });
  });

  it("no action at night says so; in EXTRA it says to wait", () => {
    expect(instruction({ ...base, hasActions: false })).toMatchObject({ key: "instruction.noActions" });
    expect(instruction({ ...base, hasActions: false, night: false })).toMatchObject({ key: "instruction.waitOthers" });
  });

  it("one line per action type; nothing left says confirm", () => {
    expect(instruction({ ...base, activeType: "INVESTIGATE" })).toMatchObject({ key: "instruction.act.INVESTIGATE" });
    expect(instruction({ ...base, activeType: "SHOT" })).toMatchObject({ key: "instruction.act.SHOT" });
    expect(instruction({ ...base, activeType: "LAST_CHANCE" })).toMatchObject({ key: "instruction.act.other" });
    expect(instruction({ ...base, activeType: null })).toMatchObject({ key: "instruction.ready" });
    expect(instruction({ ...base, confirmed: true, activeType: "PROTECT" })).toMatchObject({ key: "instruction.confirmed" });
  });

  it("pack, lead: the attack, the victims (one or two) and agreed", () => {
    expect(instruction(pack({ step: "attacker", lead: null, isLead: false }))).toMatchObject({ key: "instruction.pack.attacker" });
    expect(instruction(pack({ step: "attack" }))).toMatchObject({ key: "instruction.pack.attackLead" });
    expect(instruction(pack({ step: "target" }))).toMatchObject({ key: "instruction.pack.targetLead" });
    expect(instruction(pack({ step: "target", double: true }))).toMatchObject({ key: "instruction.pack.target2Lead" });
    expect(instruction(pack({ step: "agreed", targets: ["nick"] }))).toMatchObject({ key: "instruction.agreedOne", params: { targets: "nick" } });
  });

  it("pack, mate: suggests, never ready, and names the lead", () => {
    const mate = { isLead: false, lead: "anna" };
    expect(instruction(pack({ step: "attack", ...mate }))).toMatchObject({ key: "instruction.pack.mateAttack", params: { wolf: "anna" }, tone: "wait" });
    expect(instruction(pack({ step: "target", ...mate }))).toMatchObject({ key: "instruction.pack.mateTarget", params: { wolf: "anna" }, tone: "wait" });
    expect(instruction(pack({ step: "target", double: true, ...mate }))).toMatchObject({ key: "instruction.pack.mateTarget2", tone: "wait" });
  });

  it("pack: disagreement in the wolf step names who is missing", () => {
    expect(instruction(pack({ step: "attacker", missing: ["japo"], lead: null, isLead: false }))).toMatchObject({ key: "instruction.disagree", params: { names: "japo" } });
  });

  it("pack, collective (no lead): everybody agrees on the victim and the confirmation waits for the mates", () => {
    const collective = { lead: null, isLead: false };
    expect(instruction(pack({ step: "target", ...collective }))).toMatchObject({ key: "instruction.pack.target" });
    expect(instruction(pack({ step: "agreed", targets: ["nick"], ...collective }))).toMatchObject({ key: "instruction.agreed", params: { targets: "nick" } });
    expect(instruction({ ...pack({ waiting: ["aiort"], ...collective }), confirmed: true })).toMatchObject({ key: "instruction.confirmedWaiting", params: { names: "aiort" } });
  });

  it("pack: the lead confirmed, the mates are told who has confirmed", () => {
    expect(instruction({ ...pack({}), confirmed: true })).toMatchObject({ key: "instruction.confirmed" });
    expect(instruction({ ...pack({ isLead: false }), confirmed: true })).toMatchObject({ key: "instruction.pack.mateConfirmed", params: { wolf: "anna" }, tone: "wait" });
  });

  it("the night plague is a tap like the others; the day report has its own line", () => {
    expect(instruction({ ...base, activeType: "PLAGUE" })).toMatchObject({ key: "instruction.act.PLAGUE" });
    expect(instruction({ ...base, night: false, hasActions: false, plagueReport: true })).toMatchObject({ key: "instruction.plagueReport" });
  });

  it("one line per new action type, and CHARM with two players asks for two", () => {
    for (const type of ["WATCH", "TRACK", "VISIT", "SWAP", "INVITE", "DISGUISE", "SCAVENGE", "CHARM", "BET"]) {
      expect(instruction({ ...base, activeType: type })).toMatchObject({ key: `instruction.act.${type}`, tone: "act" });
    }
    expect(instruction({ ...base, activeType: "CHARM", count: 1 })).toMatchObject({ key: "instruction.act.CHARM" });
    expect(instruction({ ...base, activeType: "CHARM", count: 2 })).toMatchObject({ key: "instruction.act.CHARM2", tone: "act" });
    // the count only matters for CHARM
    expect(instruction({ ...base, activeType: "SWAP", count: 2 })).toMatchObject({ key: "instruction.act.SWAP" });
  });

  it("tone: act, ready or wait for every kind of line", () => {
    expect(instruction({ ...base, hidden: true }).tone).toBe("act");
    expect(instruction({ ...base, activeType: "SHOT" }).tone).toBe("act");
    expect(instruction({ ...base, activeType: null }).tone).toBe("ready");
    expect(instruction({ ...base, hasActions: false }).tone).toBe("ready");
    expect(instruction({ ...base, dead: true }).tone).toBe("wait");
    expect(instruction({ ...base, confirmed: true, activeType: "PROTECT" }).tone).toBe("wait");
    expect(instruction({ ...base, hasActions: false, night: false }).tone).toBe("wait");
    expect(instruction({ ...pack({ step: "target" }), hidden: false }).tone).toBe("act");
    expect(instruction(pack({ step: "attacker", missing: ["japo"], lead: null, isLead: false })).tone).toBe("wait");
    expect(instruction(pack({ step: "agreed" })).tone).toBe("ready");
    expect(instruction({ ...pack({ waiting: ["aiort"] }), confirmed: true }).tone).toBe("wait");
  });
});
