import { describe, expect, it } from "vitest";
import type { Option, Options } from "./playState";
import {
  attacksOf,
  chooseAttack,
  draftFromPending,
  isConfirmed,
  needsWolf,
  packArrows,
  packRequest,
  packView,
  parseDraft,
  tapPack,
  waitingFor,
  withImplied,
  wolvesOf,
  type PackDraft,
} from "./packState";

const targets = ["carl", "dina"];
const maul = (actors: string[], collective = false): Option => ({ type: "MAUL", actors, targets, collective, required: true });
const explore = (actor: string): Option => ({ type: "EXPLORE", actors: [actor], targets, collective: false, required: true });
const rage = (actor: string): Option => ({ type: "RAGE", actors: [actor], targets: ["carl", "dina", "eva"], collective: false, required: true });

const opts = (actions: Option[], pack: string[], pending: Options["pending"] = []): Options =>
  ({ round: 1, phase: "NIGHT", subphase: "NIGHT", actions, pack, pending, plagueReports: [] }) as unknown as Options;

const none: PackDraft = { attack: null, actor: null, targets: [] };
const d = (attack: PackDraft["attack"], actor: string | null, t: string[] = []): PackDraft => ({ attack, actor, targets: t });
const row = (sender: string, type: Options["pending"][number]["type"], actor: string, target: string | null) => ({ sender, type, actor, target });

describe("wolves and attacks", () => {
  it("the wolves are the unique actors; an explorer with a normal maul has two attacks", () => {
    const o = opts([maul(["anna", "eva"]), explore("eva")], ["anna", "eva"]);
    expect(wolvesOf(o)).toEqual(["anna", "eva"]);
    expect(attacksOf(o, "eva")).toEqual(["MAUL", "EXPLORE"]);
    expect(attacksOf(o, "anna")).toEqual(["MAUL"]);
  });

  it("the designated wolf matters only with several wolves and a non-collective MAUL or an effect", () => {
    expect(needsWolf(opts([maul(["anna", "bob"], true)], ["anna", "bob"]))).toBe(false);
    expect(needsWolf(opts([maul(["anna", "bob"])], ["anna", "bob"]))).toBe(true);
    expect(needsWolf(opts([maul(["anna", "bob"], true), explore("eva")], ["anna", "bob", "eva"]))).toBe(true);
    expect(needsWolf(opts([maul(["anna"])], ["anna"]))).toBe(false);
  });

  it("with several wolves and no designated one the attack is a collective MAUL", () => {
    expect(withImplied(opts([maul(["anna", "bob"], true)], ["anna", "bob"]), none)).toEqual({ attack: "MAUL", actor: null, targets: [] });
  });
});

describe("lead and mates", () => {
  const two = opts([maul(["anna"]), maul(["bob"])], ["anna", "bob"]);

  it("no lead until the wolves agree: the attacker step, missing the mates who chose another wolf", () => {
    const v = packView(two, "anna", d(null, "anna"), { bob: d(null, "bob") });
    expect(v.lead).toBeNull();
    expect(v.step).toBe("attacker");
    expect(v.missing).toEqual(["bob"]);
  });

  it("agreed on a wolf: he is the lead and chooses the victim; a mate is never agreed and misses nothing", () => {
    const drafts = { anna: d(null, "anna"), bob: d(null, "anna") };
    const lead = packView(two, "anna", d(null, "anna"), drafts);
    expect(lead.lead).toBe("anna");
    expect(lead.isLead).toBe(true);
    expect(lead.step).toBe("target"); // a single-attack wolf has no attack to choose
    expect(lead.missing).toEqual([]);
    const mate = packView(two, "bob", d(null, "anna"), drafts);
    expect(mate.isLead).toBe(false);
    expect(mate.step).toBe("target");
    expect(mate.missing).toEqual([]);
  });

  it("a mate's different victim does not block the lead", () => {
    const drafts = { bob: d("MAUL", "anna", ["dina"]) };
    const lead = packView(two, "anna", d("MAUL", "anna", ["carl"]), drafts);
    expect(lead.step).toBe("agreed");
    expect(lead.missing).toEqual([]);
  });

  it("a mate is never ready, even with his victim chosen", () => {
    const drafts = { bob: d("MAUL", "anna", ["carl"]) };
    const mate = packView(two, "bob", d("MAUL", "anna", ["carl"]), drafts);
    expect(mate.step).not.toBe("agreed");
    expect(isConfirmed(two, "bob", d("MAUL", "anna", ["carl"]))).toBe(false);
  });

  it("a mate's victims are limited to one (two for RAGE) and come from the lead's attack", () => {
    const r = opts([rage("anna"), explore("bob")], ["anna", "bob"]);
    const drafts = { anna: d("RAGE", "anna", ["carl", "dina"]) };
    expect(tapPack(r, "bob", d("RAGE", "anna"), drafts, "eva")).toEqual(d("RAGE", "anna", ["eva"]));
  });

  it("the lead confirmed locks the wolf: mates' taps do nothing and their attack is the lead's", () => {
    const pending = [row("anna", "MAUL", "anna", "carl")];
    const o = opts([maul(["anna"]), maul(["bob"])], ["anna", "bob"], pending);
    const drafts = { anna: d("MAUL", "anna", ["carl"]) };
    const mate = packView(o, "bob", none, drafts);
    expect(mate.leadConfirmed).toBe(true);
    expect(mate.lead).toBe("anna");
    expect(mate.attack).toBe("MAUL");
    expect(tapPack(o, "bob", none, drafts, "dina")).toEqual(none);
    expect(isConfirmed(o, "bob", none)).toBe(true);
    expect(isConfirmed(o, "anna", d("MAUL", "anna", ["carl"]))).toBe(true);
    expect(isConfirmed(o, "anna", d("MAUL", "anna", ["dina"]))).toBe(false);
  });

  it("with the lead confirmed, the lead can still change the victim and confirm again", () => {
    const o = opts([maul(["anna"]), maul(["bob"])], ["anna", "bob"], [row("anna", "MAUL", "anna", "carl")]);
    expect(tapPack(o, "anna", d("MAUL", "anna", ["carl"]), {}, "dina")).toEqual(d("MAUL", "anna", ["dina"]));
    expect(isConfirmed(o, "anna", d("MAUL", "anna", ["dina"]))).toBe(false);
  });

  it("a wolf + a second wolf with a normal MAUL: the lead's draft is requested, not the mate's", () => {
    const o = opts([maul(["anna"]), maul(["bob"])], ["anna", "bob"]);
    expect(packRequest(o, "anna", d("MAUL", "anna", ["carl"]))).toEqual([{ actor: "anna", type: "MAUL", target: "carl" }]);
    expect(packRequest(o, "bob", d("MAUL", "anna", ["carl"]))).toEqual([]);
  });
});

describe("wolf step: choosing yourself draws a loop", () => {
  const two = opts([maul(["anna"]), maul(["bob"])], ["anna", "bob"]);

  it("I choose myself and the mate chose nobody: one arrow from me to me", () => {
    expect(packArrows(two, "anna", d(null, "anna"), { bob: d(null, null) })).toEqual([
      { from: "anna", to: "anna", tone: "evil", faint: false },
    ]);
  });

  it("the mate chose himself: his loop is faint, mine solid", () => {
    expect(packArrows(two, "anna", d(null, "anna"), { bob: d(null, "bob") })).toEqual([
      { from: "bob", to: "bob", tone: "evil", faint: true },
      { from: "anna", to: "anna", tone: "evil", faint: false },
    ]);
  });
});

describe("collective case unchanged", () => {
  it("two normal wolves, collective: everybody agrees on the victim and confirms; no wolf step", () => {
    const o = opts([maul(["anna", "bob"], true)], ["anna", "bob"]);
    expect(packView(o, "anna", d(null, null, ["carl"]), { bob: d(null, null, ["dina"]) }).step).toBe("target");
    expect(packView(o, "anna", d(null, null, ["carl"]), { bob: d(null, null, ["carl"]) }).step).toBe("agreed");
    expect(packView(o, "anna", d(null, null, ["carl"]), { bob: d(null, null, ["carl"]) }).missing).toEqual([]);
    expect(packRequest(o, "anna", d("MAUL", null, ["carl"]))).toEqual([{ actor: "anna", type: "MAUL", target: "carl" }]);
    expect(waitingFor(o, "anna", d("MAUL", null, ["carl"]))).toEqual(["bob"]);
  });
});

describe("special powers as lead", () => {
  it("a wolf with an explorer effect: the lead chooses the attack first, then the victims", () => {
    const o = opts([maul(["anna", "bob"]), explore("bob")], ["anna", "bob"]);
    const drafts = { anna: d(null, "bob"), bob: d(null, "bob") };
    expect(packView(o, "bob", d(null, "bob"), drafts).lead).toBe("bob");
    expect(packView(o, "bob", d(null, "bob"), drafts).step).toBe("attack");
    expect(packView(o, "bob", d("EXPLORE", "bob"), drafts).step).toBe("target");
    expect(packView(o, "anna", d(null, "bob"), drafts).step).toBe("attack");
  });

  it("an explorer lead with EXPLORE and a victim: a wolf mate suggests", () => {
    const o = opts([maul(["anna", "bob"]), explore("bob")], ["anna", "bob"], [row("bob", "EXPLORE", "bob", "carl")]);
    expect(packView(o, "anna", none, { bob: d("EXPLORE", "bob", ["carl"]) }).leadConfirmed).toBe(true);
    expect(isConfirmed(o, "anna", none)).toBe(true);
  });

  it("a berserker (RAGE) lead chooses two victims, a mate gets at most two suggestions", () => {
    const o = opts([maul(["anna", "bob"]), rage("bob")], ["anna", "bob"]);
    const drafts = { anna: d(null, "bob"), bob: d("RAGE", "bob", ["carl", "dina"]) };
    expect(packView(o, "bob", d("RAGE", "bob", ["carl", "dina"]), drafts).step).toBe("agreed");
    expect(packView(o, "anna", d(null, "bob"), drafts).step).toBe("target");
    expect(packRequest(o, "bob", d("RAGE", "bob", ["carl", "dina"]))).toEqual([
      { actor: "bob", type: "RAGE", target: "carl" },
      { actor: "bob", type: "RAGE", target: "dina" },
    ]);
  });
});

describe("tapping and draft helpers", () => {
  const o = opts([maul(["anna", "bob"]), explore("bob")], ["anna", "bob"]);

  it("a tap on a wolf chooses him (clearing attack and victims); a second tap clears him", () => {
    expect(tapPack(o, "anna", none, {}, "bob")).toEqual(d(null, "bob"));
    expect(tapPack(o, "anna", d(null, "bob"), {}, "bob")).toEqual(d(null, null));
  });

  it("chooseAttack keeps the wolf and clears the victims", () => {
    expect(chooseAttack(d("MAUL", "bob", ["carl"]), "EXPLORE")).toEqual(d("EXPLORE", "bob"));
  });

  it("parseDraft accepts a stored draft and rejects anything else", () => {
    expect(parseDraft(JSON.stringify(d("MAUL", "anna", ["carl"])))).toEqual(d("MAUL", "anna", ["carl"]));
    expect(parseDraft(null)).toBeNull();
    expect(parseDraft("not json")).toBeNull();
    expect(parseDraft(JSON.stringify({ attack: "NOPE", actor: null, targets: [] }))).toBeNull();
  });

  it("draftFromPending reads a member's confirmed rows", () => {
    const pending = [row("anna", "MAUL", "anna", "carl")];
    expect(draftFromPending(opts([], [], pending), "anna")).toEqual(d("MAUL", "anna", ["carl"]));
    expect(draftFromPending(opts([], [], pending), "bob")).toEqual(none);
  });

  it("packArrows: the lead's victims solid, a mate's suggestions faint", () => {
    const arrows = packArrows(o, "anna", d("MAUL", "anna", ["carl"]), { bob: d(null, "anna", ["dina"]) });
    expect(arrows).toEqual([
      { from: "bob", to: "dina", tone: "evil", faint: true },
      { from: "anna", to: "carl", tone: "evil", faint: false },
    ]);
  });
});
