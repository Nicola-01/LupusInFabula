import type { RoleName } from "@/api/types";
import type { Arrow } from "../table/GameTable";
import type { ActionRequest, Option, Options } from "./playState";

/** The pack's attack, and the draft each member makes of it (also sent live on the WebSocket). */
export type PackAttack = "MAUL" | "EXPLORE" | "RAGE";
// each attack wears the icon of the role it belongs to
export const ATTACK_ROLE: Record<PackAttack, RoleName> = { MAUL: "WOLF", EXPLORE: "EXPLORER", RAGE: "BERSERKER" };
export type PackDraft = { attack: PackAttack | null; actor: string | null; targets: string[] };
/**
 * The step, in order: the wolf (until the pack agrees on who attacks), the attack (only when that wolf has several attacks and no
 * normal one: otherwise the normal attack is the default), the victims, then agreed (only the lead can be agreed: he confirms).
 */
export type PackStep = "attacker" | "attack" | "target" | "agreed";

export type PackView = {
  step: PackStep;
  /** Members whose choice in this step is not equal to mine (empty while I have not chosen, and in the lead's steps). */
  missing: string[];
  /** The wolf who decides and confirms: the agreed one, or the one who confirmed; null while not agreed and in the collective case. */
  lead: string | null;
  isLead: boolean;
  /** The lead confirmed: the wolf is locked, the others only suggest. */
  leadConfirmed: boolean;
  /** The wolf the attacks and the victims refer to: the lead, else my own. */
  actor: string | null;
  /** The attack the victims refer to: mine when I am the lead (or the attack is collective), else the lead's once chosen, else mine. */
  attack: PackAttack | null;
  targets: string[];
  attackerNeeded: boolean;
  /** The attacks of that wolf, to choose from (more than one: the attack can be picked). */
  attacks: PackAttack[];
  /** For each attack, the members who really chose it (me included). The default normal attack is not a choice: not counted. */
  attackBy: Record<string, string[]>;
};

const PACK_ATTACKS: string[] = ["MAUL", "EXPLORE", "RAGE"];
export const isPackAttack = (type: string) => PACK_ATTACKS.includes(type);

const packOptions = (o: Options): Option[] => o.actions.filter((a) => isPackAttack(a.type));

/** The option of an attack by a wolf: by type and actor (an explorer or a berserker has one option per seat). */
export function optionFor(o: Options, attack: string | null, actor: string | null): Option | undefined {
  const opts = packOptions(o).filter((x) => x.type === attack);
  return actor === null ? opts[0] : opts.find((x) => x.actors.includes(actor));
}

/** Every wolf of the pack's options, once each. */
export const wolvesOf = (o: Options): string[] => [...new Set(packOptions(o).flatMap((x) => x.actors))];

/** The attacks one wolf can make, in PACK_ATTACKS order. */
export const attacksOf = (o: Options, wolf: string): PackAttack[] =>
  PACK_ATTACKS.filter((a) => packOptions(o).some((x) => x.type === a && x.actors.includes(wolf))) as PackAttack[];

const collectiveMaul = (o: Options) => packOptions(o).some((x) => x.type === "MAUL" && x.collective);

/** The designated wolf matters: several wolves, and a MAUL that is not collective, or an EXPLORE or RAGE. */
export const needsWolf = (o: Options): boolean =>
  wolvesOf(o).length > 1 && packOptions(o).some((x) => (x.type === "MAUL" ? !x.collective : x.type === "EXPLORE" || x.type === "RAGE"));

/** With a master: the pack's attacks as one entry, in the place of the first, with every wolf as actor. Required: the pack cannot skip. */
export function mergePack(o: Options, attack: PackAttack): Options {
  const opts = packOptions(o);
  if (opts.length === 0) return o;
  const chosen = opts.find((x) => x.type === attack) ?? opts[0];
  const merged: Option = { ...chosen, actors: wolvesOf(o), collective: chosen.collective && !needsWolf(o), required: true };
  return { ...o, actions: o.actions.flatMap((a) => (a === opts[0] ? [merged] : isPackAttack(a.type) ? [] : [a])) };
}

/** Several wolves and no designated one: everybody agrees on the victim and confirms. */
const collectiveCase = (o: Options) => !needsWolf(o) && wolvesOf(o).length > 1;

/** The pack's confirmed attack: the member whose pending row is a pack attack (null in the collective case). */
export function leadConfirmedBy(o: Options): string | null {
  if (collectiveCase(o)) return null;
  return o.pending.find((p) => isPackAttack(p.type) && o.pack.includes(p.sender))?.sender ?? null;
}

/**
 * The draft with what the options already decide: the wolf (the only one, or the chosen one when it matters) and the attack
 * (the only one of that wolf, else the chosen one if it still has it, else the normal attack MAUL by default). Several wolves and
 * no designated one: a collective MAUL.
 */
export function withImplied(o: Options, d: PackDraft): PackDraft {
  const wolves = wolvesOf(o);
  if (wolves.length === 0) return d;
  if (collectiveCase(o)) return { attack: "MAUL", actor: null, targets: d.targets };
  const wolf = needsWolf(o) ? d.actor : wolves[0];
  if (wolf === null) return { attack: null, actor: null, targets: d.targets };
  const choices = attacksOf(o, wolf);
  const attack =
    choices.length === 1 ? choices[0] : d.attack !== null && choices.includes(d.attack) ? d.attack : choices.includes("MAUL") ? "MAUL" : null;
  return { attack, actor: wolf, targets: d.targets };
}

/** The draft a member already confirmed (his pack rows in options.pending), or the empty one. */
export function draftFromPending(o: Options, sender: string): PackDraft {
  const rows = o.pending.filter((p) => p.sender === sender && isPackAttack(p.type));
  if (rows.length === 0) return { attack: null, actor: null, targets: [] };
  return {
    attack: rows[0].type as PackAttack,
    actor: rows[0].actor,
    targets: rows.flatMap((r) => (r.target === null ? [] : [r.target])),
  };
}

/** A draft read back from the session (the wolf choice lives only there until the lead confirms); null when it is not a draft. */
export function parseDraft(raw: string | null): PackDraft | null {
  if (raw === null) return null;
  try {
    const x = JSON.parse(raw) as Record<string, unknown> | null;
    if (typeof x !== "object" || x === null) return null;
    const { attack, actor, targets } = x;
    const attackOk = attack === null || (typeof attack === "string" && PACK_ATTACKS.includes(attack));
    const actorOk = actor === null || typeof actor === "string";
    const targetsOk = Array.isArray(targets) && targets.every((t) => typeof t === "string");
    return attackOk && actorOk && targetsOk ? { attack: attack as PackAttack | null, actor: actor as string | null, targets: targets as string[] } : null;
  } catch {
    return null;
  }
}

const hasChoice = (d: PackDraft) => d.attack !== null || d.actor !== null || d.targets.length > 0;

/** A mate's live draft if it has any choice, otherwise what he confirmed (what he really chose, without the default). */
function rawDraftOf(o: Options, member: string, drafts: Record<string, PackDraft>): PackDraft {
  const live = drafts[member];
  return live && hasChoice(live) ? live : draftFromPending(o, member);
}

function draftOf(o: Options, member: string, drafts: Record<string, PackDraft>): PackDraft {
  return withImplied(o, rawDraftOf(o, member, drafts));
}

/** The wolf all the members named, when they all named the same one. */
const agreedWolf = (actors: (string | null)[]): string | null => {
  const first = actors[0] ?? null;
  return first !== null && actors.every((a) => a === first) ? first : null;
};

const setKey = (xs: string[]) => [...xs].sort().join("|");

/** How many victims an attack takes. */
const victimsOf = (attack: PackAttack | null) => (attack === "RAGE" ? 2 : 1);

/**
 * Where the pack is. Until the members agree on the wolf there is no lead (the wolf step). With a lead: he alone chooses the attack
 * and the victims and confirms; the others suggest (their steps never agree, their missing list stays empty). Collective case: everybody
 * agrees on the victim, as before.
 */
export function packView(o: Options, me: string | undefined, mine: PackDraft, drafts: Record<string, PackDraft>): PackView {
  const mineE = withImplied(o, mine);
  const mates = o.pack.filter((m) => m !== me);
  const byName = (m: string) => (m === me ? mineE : draftOf(o, m, drafts));
  const wolfNeeded = needsWolf(o);
  const collective = collectiveCase(o);
  const confirmedBy = leadConfirmedBy(o);
  const lead = collective ? null : (confirmedBy ?? (wolfNeeded ? agreedWolf(o.pack.map((m) => byName(m).actor)) : (wolvesOf(o)[0] ?? null)));
  const isLead = lead !== null && lead === me;
  const attackWolf = lead ?? mineE.actor;
  const attacks = collective || attackWolf === null ? [] : attacksOf(o, attackWolf);
  const attackBy: Record<string, string[]> = {};
  // the default is not a suggestion: only the attacks really chosen count
  for (const a of PACK_ATTACKS) attackBy[a] = o.pack.filter((m) => (m === me ? mine : rawDraftOf(o, m, drafts)).attack === a);
  const attack = lead !== null && !isLead && !collective ? (byName(lead).attack ?? mineE.attack) : mineE.attack;
  const base = { lead, isLead, leadConfirmed: confirmedBy !== null, actor: attackWolf, attack, targets: mineE.targets, attackerNeeded: wolfNeeded, attacks, attackBy };
  const stop = (step: PackStep, mineHas: boolean, differs: (d: PackDraft) => boolean): PackView => ({
    ...base,
    step,
    missing: mineHas ? mates.filter((m) => differs(byName(m))) : [],
  });

  if (collective) {
    const sameVictims = mates.every((m) => setKey(byName(m).targets) === setKey(mineE.targets));
    if (!sameVictims || mineE.targets.length !== 1) {
      return stop("target", mineE.targets.length > 0, (d) => setKey(d.targets) !== setKey(mineE.targets));
    }
    return { ...base, step: "agreed", missing: [] };
  }
  if (lead === null) return stop("attacker", mineE.actor !== null, (d) => d.actor !== mineE.actor);
  if (isLead) {
    if (mineE.attack === null) return { ...base, step: "attack", missing: [] };
    if (mineE.targets.length !== victimsOf(mineE.attack))return { ...base, step: "target", missing: [] };
    return { ...base, step: "agreed", missing: [] };
  }
  // a mate suggests: the attack of the lead (or his own, until he chose one), then victims; never agreed
  if (attack === null) return { ...base, step: "attack", missing: [] };
  return { ...base, step: "target", missing: [] };
}

/** Changing my attack keeps my wolf and my victims; only RAGE has two, so any other attack drops the second. */
export function chooseAttack(mine: PackDraft, attack: PackAttack): PackDraft {
  return { ...mine, attack, targets: mine.targets.slice(0, victimsOf(attack)) };
}

/**
 * One tap on the table during the pack's choice. Before the lead confirms, a possible wolf is chosen (the attack and the targets are
 * cleared; a second tap clears him). After the lead confirmed, the wolf is locked and a mate's taps do nothing. Victims: the
 * attack's option of the lead's wolf; RAGE keeps two, the others one.
 */
export function tapPack(o: Options, me: string | undefined, mine: PackDraft, drafts: Record<string, PackDraft>, username: string): PackDraft {
  const v = packView(o, me, mine, drafts);
  if (v.leadConfirmed && !v.isLead) return mine;
  if (needsWolf(o) && wolvesOf(o).includes(username)) {
    if (v.leadConfirmed) return mine;
    return { ...mine, actor: v.actor === username ? null : username, attack: null, targets: [] };
  }
  if (v.step === "attacker" || v.step === "attack") return mine;
  const valid = optionFor(o, v.attack, v.actor)?.targets ?? [];
  if (!valid.includes(username)) return mine;
  if (v.attack === "RAGE") {
    if (v.targets.includes(username)) return { ...mine, targets: v.targets.filter((t) => t !== username) };
    return { ...mine, targets: v.targets.length < 2 ? [...v.targets, username] : [v.targets[0], username] };
  }
  return { ...mine, targets: v.targets[0] === username ? [] : [username] };
}

/**
 * Rows to send for an agreed draft: only by the one who decides (the wolf whose actor is me), or by everybody in the collective case.
 * MAUL with the wolf (a collective one takes the option's first actor), EXPLORE with its wolf, RAGE with two rows.
 */
export function packRequest(o: Options, me: string | undefined, draft: PackDraft): ActionRequest[] {
  const d = withImplied(o, draft);
  if (!collectiveCase(o) && d.actor !== me) return [];
  const opt = optionFor(o, d.attack, d.actor);
  if (!d.attack || !opt) return [];
  const actor = d.actor ?? (needsWolf(o) ? null : opt.actors[0]);
  if (!actor) return [];
  const targets = d.attack === "RAGE" ? d.targets.slice(0, 2) : d.targets.slice(0, 1);
  if (targets.length === 0 || (d.attack === "RAGE" && targets.length < 2)) return [];
  return targets.map((target) => ({ actor, type: d.attack as PackAttack, target }));
}

/** The draft as the server keeps it: a collective MAUL has no wolf of its own; the targets sorted. */
const canon = (o: Options, d: PackDraft) => {
  const e = withImplied(o, d);
  const collective = e.attack === "MAUL" && collectiveMaul(o);
  return JSON.stringify({ attack: e.attack, actor: collective ? null : e.actor, targets: [...e.targets].sort() });
};

/**
 * Lead: my confirmed rows equal my draft. Mate: the lead confirmed. Collective case: my rows equal my draft.
 */
export function isConfirmed(o: Options, me: string | undefined, mine: PackDraft): boolean {
  if (me === undefined) return false;
  const mineSent = () => o.pending.some((p) => p.sender === me && isPackAttack(p.type)) && canon(o, draftFromPending(o, me)) === canon(o, mine);
  if (collectiveCase(o)) return mineSent();
  const lead = leadConfirmedBy(o);
  if (lead === null) return false;
  return lead === me ? mineSent() : true;
}

/** Mates whose confirmed rows are not my confirmed rows yet (collective case only: the lead's confirmation is the pack's). */
export function waitingFor(o: Options, me: string | undefined, mine: PackDraft): string[] {
  if (!collectiveCase(o)) return [];
  const mineKey = canon(o, mine);
  return o.pack.filter((m) => m !== me && canon(o, draftFromPending(o, m)) !== mineKey);
}

const arrow = (from: string, to: string, faint: boolean): Arrow => ({ from, to, tone: "evil", faint });

/**
 * Arrows of the choices in progress, each from the member who made it: in the wolf step, to the wolf he chose; in the other steps,
 * to his victim(s). Mine solid, the mates' faint (their suggestions stay). Confirmed rows of members outside the pack are faint too.
 */
export function packArrows(o: Options, me: string | undefined, mine: PackDraft, drafts: Record<string, PackDraft>): Arrow[] {
  const v = packView(o, me, mine, drafts);
  const order = [...o.pack.filter((m) => m !== me), ...o.pack.filter((m) => m === me)];
  const members = order.flatMap((m) => {
    const d = m === me ? withImplied(o, mine) : draftOf(o, m, drafts);
    const faint = m !== me;
    // a member who chose himself points at his own seat (a loop, see selfLoop)
    if (v.step === "attacker") return d.actor !== null ? [arrow(m, d.actor, faint)] : [];
    // a mate may still hold two suggestions after the lead left RAGE
    return d.targets.slice(0, victimsOf(v.attack)).map((t) => arrow(m, t, faint));
  });
  const outside = o.pending.flatMap((p) =>
    isPackAttack(p.type) && p.target !== null && p.sender !== me && !o.pack.includes(p.sender) ? [arrow(p.sender, p.target, true)] : [],
  );
  return [...members, ...outside];
}

/** The victims of the berserk attack in the order chosen, for their numbers on the table: the lead's (not the mates' suggestions); none for another attack. */
export function rageTargets(o: Options, me: string | undefined, mine: PackDraft, drafts: Record<string, PackDraft>): string[] {
  const v = packView(o, me, mine, drafts);
  if (v.attack !== "RAGE" || v.lead === null) return [];
  return v.isLead ? v.targets : draftOf(o, v.lead, drafts).targets;
}
