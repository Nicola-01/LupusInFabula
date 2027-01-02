import { describe, expect, it } from "vitest";
import type { Option, Options } from "./playState";
import {
  attacksOf,
  chooseAttack,
  draftFromPending,
  isConfirmed,
  mergePack,
  needsWolf,
  packArrows,
  packRequest,
  packView,
  parseDraft,
  rageTargets,
  tapPack,
  waitingFor,
  withImplied,
  wolvesOf,
  type PackDraft,
} from "./packState";

const targets = ["carl", "dina"];
const maul = (actors: string[], collective = false): Option => ({ type: "MAUL", actors, targets, count: 1, collective, required: true });
const explore = (actor: string): Option => ({ type: "EXPLORE", actors: [actor], targets, count: 1, collective: false, required: true });
const rage = (actor: string): Option => ({ type: "RAGE", actors: [actor], targets: ["carl", "dina", "eva"], count: 1, collective: false, required: true });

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

  it("a mate who suggested another attack can go back to the lead's", () => {
    const o = opts([maul(["anna", "bob"]), explore("bob")], ["anna", "bob"]);
    const drafts = { bob: d("MAUL", "bob") };
    expect(packView(o, "anna", d("EXPLORE", "bob"), drafts).attack).toBe("MAUL");
    expect(packView(o, "anna", d("EXPLORE", "bob"), drafts).attackBy.EXPLORE).toEqual(["anna"]);
    const back = chooseAttack(d("EXPLORE", "bob"), "MAUL");
    const v = packView(o, "anna", back, drafts);
    expect(v.attackBy.MAUL).toEqual(["anna", "bob"]);
    expect(v.attackBy.EXPLORE).toEqual([]);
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
  it("a wolf with an explorer effect: the normal attack is the default, the victims come next", () => {
    const o = opts([maul(["anna", "bob"]), explore("bob")], ["anna", "bob"]);
    const drafts = { anna: d(null, "bob"), bob: d(null, "bob") };
    expect(packView(o, "bob", d(null, "bob"), drafts).lead).toBe("bob");
    expect(packView(o, "bob", d(null, "bob"), drafts).step).toBe("target");
    expect(packView(o, "bob", d(null, "bob"), drafts).attack).toBe("MAUL");
    expect(packView(o, "bob", d("EXPLORE", "bob"), drafts).step).toBe("target");
    expect(packView(o, "anna", d(null, "bob"), drafts).step).toBe("target");
    expect(packView(o, "anna", d(null, "bob"), drafts).attack).toBe("MAUL");
  });

  it("a wolf with several attacks and no normal one (explorer and berserker): the attack step", () => {
    const o = opts([explore("bob"), rage("bob")], ["anna", "bob"]);
    expect(packView(o, "bob", d(null, "bob"), {}).step).toBe("attack");
    expect(packView(o, "bob", d("RAGE", "bob"), {}).step).toBe("target");
  });

  it("a lone wolf with MAUL and EXPLORE: a victim tap is enough, the normal attack is requested", () => {
    const o = opts([maul(["eva"]), explore("eva")], ["eva"]);
    const picked = tapPack(o, "eva", none, {}, "carl");
    expect(packView(o, "eva", picked, {}).step).toBe("agreed");
    expect(packRequest(o, "eva", picked)).toEqual([{ actor: "eva", type: "MAUL", target: "carl" }]);
  });

  it("nobody chose an attack: the default is not counted in attackBy", () => {
    const o = opts([maul(["anna", "bob"]), explore("bob")], ["anna", "bob"]);
    const v = packView(o, "anna", d(null, "bob"), { bob: d(null, "bob") });
    expect(v.attackBy.MAUL).toEqual([]);
    expect(v.attackBy.EXPLORE).toEqual([]);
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

  it("chooseAttack keeps the wolf and the victims; only RAGE keeps two, so another attack drops the second", () => {
    expect(chooseAttack(d("MAUL", "bob", ["carl"]), "EXPLORE")).toEqual(d("EXPLORE", "bob", ["carl"]));
    expect(chooseAttack(d(null, "bob", ["carl"]), "EXPLORE")).toEqual(d("EXPLORE", "bob", ["carl"]));
    expect(chooseAttack(d("MAUL", "bob", ["carl"]), "RAGE")).toEqual(d("RAGE", "bob", ["carl"]));
    expect(chooseAttack(d("RAGE", "bob", ["carl", "dina"]), "MAUL")).toEqual(d("MAUL", "bob", ["carl"]));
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

  it("packArrows: a mate keeps two suggestions, but after the lead left RAGE only one arrow is drawn from him", () => {
    const pack = opts([maul(["anna", "bob"]), rage("bob")], ["anna", "bob"]);
    const arrows = packArrows(pack, "bob", d("MAUL", "bob", ["carl"]), { anna: d("RAGE", "bob", ["carl", "dina"]) });
    expect(arrows.filter((a) => a.from === "anna")).toEqual([{ from: "anna", to: "carl", tone: "evil", faint: true }]);
  });

  it("rageTargets: the lead's two victims, seen by the lead and by a mate; none once the lead is not on RAGE", () => {
    const pack = opts([maul(["anna", "bob"]), rage("bob")], ["anna", "bob"]);
    const bobRage = { bob: d("RAGE", "bob", ["dina", "carl"]) };
    expect(rageTargets(pack, "bob", d("RAGE", "bob", ["dina", "carl"]), { anna: d("RAGE", "bob", ["eva"]) })).toEqual(["dina", "carl"]);
    expect(rageTargets(pack, "anna", d("RAGE", "bob", ["eva"]), bobRage)).toEqual(["dina", "carl"]);
    expect(rageTargets(pack, "bob", d("MAUL", "bob", ["dina", "carl"]), { anna: d(null, "bob", ["eva"]) })).toEqual([]);
  });
});

describe("mergePack", () => {
  const look: Option = { type: "LOOK", actors: ["mia"], targets: ["carl"], count: 1, collective: false, required: true };

  it("MAUL, EXPLORE and RAGE become one entry in the first one's place, with every wolf; the attack sets the count", () => {
    const o = opts([look, maul(["anna", "bob"]), explore("bob"), { ...rage("bob"), count: 2 }], ["anna", "bob"]);
    const m = mergePack(o, "RAGE");
    expect(m.actions.map((a) => a.type)).toEqual(["LOOK", "RAGE"]);
    expect(m.actions[1]).toMatchObject({ actors: ["anna", "bob"], count: 2, collective: false, required: true });
  });

  it("stays collective with only a collective MAUL, and stops being collective once an EXPLORE is there too", () => {
    expect(mergePack(opts([maul(["anna", "bob"], true)], ["anna", "bob"]), "MAUL").actions[0].collective).toBe(true);
    expect(mergePack(opts([maul(["anna", "bob"], true), explore("bob")], ["anna", "bob"]), "MAUL").actions[0].collective).toBe(false);
  });

  it("without a pack action the options are the same object", () => {
    const o = opts([look], ["mia"]);
    expect(mergePack(o, "MAUL")).toBe(o);
  });
});
