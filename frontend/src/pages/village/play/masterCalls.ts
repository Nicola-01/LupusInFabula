import type { RoleName, S } from "@/api/types";
import type { TranslateFn } from "@/i18n";
import { isActionEntry } from "./playState";
import { isPackAttack } from "./packState";

type Options = S["ActionsResponse"];
type Player = S["GamePlayerResponse"];
type ActionType = S["ActionOptionResponse"]["type"];

/** A row of the master's call list: an action entry (index into options.actions), or a player with nothing to send tonight (no index). Role null = the whole pack. */
export type Call = { role: RoleName | null; index: number } | { role: RoleName; player: string; dead: boolean };

type CallEntry = readonly [ActionType, RoleName | null];

/**
 * The night actions the master calls, grouped by faction in the order shown: wolves, villagers, neutral, victory stealers. Role null = the whole pack.
 * The explorer and the berserker are called with the pack (their attacks are MAUL's row), so they have no row of their own.
 */
const CALL_GROUPS: readonly (readonly CallEntry[])[] = [
  [["MAUL", null], ["POINT", "DORKY"]],
  [["VISIT", "HARLOT"], ["PROTECT", "KNIGHT"], ["LOOK", "MEDIUM"], ["INVESTIGATE", "SEER"], ["SHOT", "SHERIFF"], ["TRACK", "TRACKER"], ["WATCH", "WATCHMAN"]],
  [["SWAP", "FERRYMAN"], ["DISGUISE", "FORGER"], ["BLOCK", "ILLUSIONIST"], ["INVITE", "INNKEEPER"], ["PLAGUE", "PLAGUE_SPREADER"]],
  [["BET", "GAMBLER"], ["CHARM", "PIPER"], ["SCAVENGE", "VULTURE"]],
];

/** The groups in one list, each sorted by the role name in the current language. */
function callOrder(t: TranslateFn): CallEntry[] {
  const name = ([, role]: CallEntry) => (role ? t(`role.${role}`) : t("call.wolves"));
  return CALL_GROUPS.flatMap((group) => [...group].sort((a, b) => name(a).localeCompare(name(b))));
}

/** The type a row is called by: a pack attack (MAUL, EXPLORE, RAGE) is the pack's MAUL row. */
const callType = (type: ActionType): ActionType => (isPackAttack(type) ? "MAUL" : type);

/** Position of an action type in the order; types not in it go last. */
const rankOf = (order: CallEntry[], type: ActionType) => {
  const i = order.findIndex(([t]) => t === callType(type));
  return i < 0 ? order.length : i;
};

/** The options with the actions in call order at night (stable); other subphases unchanged. Does not mutate its input. */
export function inCallOrder(options: Options, t: TranslateFn): Options {
  if (options.subphase !== "NIGHT") return options;
  const order = callOrder(t);
  return { ...options, actions: [...options.actions].sort((a, b) => rankOf(order, a.type) - rankOf(order, b.type)) };
}

/** The rows the master calls, in call order. At night every player whose role is called and who is not acting gets a row, dead or alive, so the order does not reveal deaths. */
export function nightCalls(options: Options, players: Player[], t: TranslateFn): Call[] {
  const order = callOrder(t);
  const seatOf = (name: string) => players.find((p) => p.username === name)?.seat ?? Number.MAX_SAFE_INTEGER;
  const rows: { rank: number; seat: number; call: Call }[] = [];
  options.actions.forEach((o, index) => {
    if (!isActionEntry(o, options.subphase)) return;
    const known = order.find(([ty]) => ty === callType(o.type));
    const role = known ? known[1] : (players.find((p) => p.username === o.actors[0])?.role ?? null);
    rows.push({ rank: rankOf(order, o.type), seat: seatOf(o.actors[0]), call: { role, index } });
  });
  if (options.subphase === "NIGHT") {
    for (const p of players) {
      if (!p.role) continue;
      const entry = order.find(([, r]) => r === p.role);
      if (!entry) continue;
      if (options.actions.some((o) => o.type === entry[0] && o.actors.includes(p.username))) continue;
      rows.push({ rank: order.indexOf(entry), seat: p.seat, call: { role: p.role, player: p.username, dead: p.dead } });
    }
  }
  return rows.sort((a, b) => a.rank - b.rank || a.seat - b.seat).map((r) => r.call);
}
