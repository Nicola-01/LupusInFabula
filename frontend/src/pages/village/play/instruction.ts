import type { MessageKey } from "@/i18n";
import type { PackStep } from "./packState";

/**
 * act: you must do something (tap, choose, turn the card, vote). ready: you can press Confirm. wait: nothing to do now
 * (dead, confirmed, waiting for the others, a mate who only suggests).
 */
export type Tone = "act" | "ready" | "wait";

/** What the player must do now: an i18n key (area game, "instruction.*"), its parameters and the tone of the line. */
export type Instruction = { key: MessageKey; params?: Record<string, string>; tone: Tone };

export type InstructionInput = {
  dead: boolean;
  night: boolean;
  /** Card face down at night or in EXTRA: the same line for everybody alive. */
  hidden: boolean;
  isVote: boolean;
  /** I am one of the voters of this ballot. */
  canVote: boolean;
  /** My choice is already sent (MASTER_FREE). For a mate of the pack: the lead has confirmed. */
  confirmed: boolean;
  /**
   * The pack's choice in progress (MASTER_FREE, pack attacking tonight), null otherwise. `lead` is the wolf who decides and
   * confirms (null while the wolves have not agreed on him, and in the collective case); `missing` is only used in the wolf step.
   */
  pack: {
    step: PackStep;
    missing: string[];
    targets: string[];
    double: boolean;
    isLead: boolean;
    lead: string | null;
    waiting: string[];
  } | null;
  /** Has an action to choose (SLEEP and votes not counted). */
  hasActions: boolean;
  /** By day: the spreader's plague report is there (it has its own POST). */
  plagueReport: boolean;
  /** Type of the first entry still to choose (the night plague included), null when nothing is left. */
  activeType: string | null;
  /** Targets of that entry (default 1): a CHARM with two asks for two players. */
  count?: number;
};

// one line per action type (keys are literal so the i18n check sees them)
const ACT: Record<string, MessageKey> = {
  INVESTIGATE: "instruction.act.INVESTIGATE",
  PROTECT: "instruction.act.PROTECT",
  SHOT: "instruction.act.SHOT",
  BLOCK: "instruction.act.BLOCK",
  LOOK: "instruction.act.LOOK",
  POINT: "instruction.act.POINT",
  REVENGE: "instruction.act.REVENGE",
  PLAGUE: "instruction.act.PLAGUE",
  WATCH: "instruction.act.WATCH",
  TRACK: "instruction.act.TRACK",
  VISIT: "instruction.act.VISIT",
  SWAP: "instruction.act.SWAP",
  INVITE: "instruction.act.INVITE",
  DISGUISE: "instruction.act.DISGUISE",
  SCAVENGE: "instruction.act.SCAVENGE",
  CHARM: "instruction.act.CHARM",
  BET: "instruction.act.BET",
};
const join = (names: string[]) => names.join(", ");

/** The one sentence the player reads above the table (MASTER_FREE). Each branch is one row of the table in pack-attack.md section 5. */
export function instruction(i: InstructionInput): Instruction {
  // by day the dead follow the same lines as the living: they vote in VOTE, and a dead Sam takes his revenge in EXTRA
  if (i.dead && i.night) return { key: "instruction.deadNight", tone: "wait" };
  if (i.hidden) return { key: "instruction.flip", tone: "act" };
  if (i.isVote) {
    if (!i.canVote) return { key: "instruction.cantVote", tone: "wait" };
    return i.confirmed ? { key: "instruction.voted", tone: "wait" } : { key: "instruction.vote", tone: "act" };
  }
  if (i.pack) {
    const p = i.pack;
    const wolf = p.lead ?? "";
    // the collective case (no lead): everybody confirms the victim
    if (p.lead === null && i.confirmed) {
      return p.waiting.length > 0
        ? { key: "instruction.confirmedWaiting", params: { names: join(p.waiting) }, tone: "wait" }
        : { key: "instruction.confirmed", tone: "wait" };
    }
    if (i.confirmed) {
      return p.isLead
        ? { key: "instruction.confirmed", tone: "wait" }
        : { key: "instruction.pack.mateConfirmed", params: { wolf }, tone: "wait" };
    }
    if (p.step === "agreed") {
      return p.lead === null
        ? { key: "instruction.agreed", params: { targets: join(p.targets) }, tone: "ready" }
        : { key: "instruction.agreedOne", params: { targets: join(p.targets) }, tone: "ready" };
    }
    if (p.step === "attacker" && p.missing.length > 0) {
      return { key: "instruction.disagree", params: { names: join(p.missing) }, tone: "wait" };
    }
    if (p.step === "attacker") return { key: "instruction.pack.attacker", tone: "act" };
    if (p.step === "attack") {
      return p.isLead ? { key: "instruction.pack.attackLead", tone: "act" } : { key: "instruction.pack.mateAttack", params: { wolf }, tone: "wait" };
    }
    // target: the lead chooses the victims, the mates suggest them
    if (p.lead === null) return { key: "instruction.pack.target", tone: "act" };
    if (p.isLead) return { key: p.double ? "instruction.pack.target2Lead" : "instruction.pack.targetLead", tone: "act" };
    return { key: p.double ? "instruction.pack.mateTarget2" : "instruction.pack.mateTarget", params: { wolf }, tone: "wait" };
  }
  if (!i.hasActions) {
    if (i.plagueReport) return { key: "instruction.plagueReport", tone: "act" };
    return i.night ? { key: "instruction.noActions", tone: "ready" } : { key: "instruction.waitOthers", tone: "wait" };
  }
  if (i.confirmed) return { key: "instruction.confirmed", tone: "wait" };
  if (i.activeType === null) return { key: "instruction.ready", tone: "ready" };
  if (i.activeType === "CHARM" && (i.count ?? 1) > 1) return { key: "instruction.act.CHARM2", tone: "act" };
  return { key: ACT[i.activeType] ?? "instruction.act.other", tone: "act" };
}
