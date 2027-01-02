import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { translate, type TranslateFn } from "@/i18n";
import { inCallOrder, nightCalls } from "./masterCalls";

type Options = S["ActionsResponse"];
type Option = S["ActionOptionResponse"];
type Player = S["GamePlayerResponse"];

const en: TranslateFn = (key, vars) => translate("en", key, vars);
const itLang: TranslateFn = (key, vars) => translate("it", key, vars);

const act = (type: Option["type"], actors: string[], targets: string[] = []): Option => ({
  type,
  actors,
  targets,
  count: 1,
  collective: false,
  required: true,
});
const player = (username: string, role: Player["role"], seat: number, dead = false): Player => ({
  username,
  role,
  seat,
  dead,
  anointed: false,
  color: null,
  deathPhase: null,
  deathRound: null,
  deathSubphase: null,
});
const night = (actions: Option[]): Options => ({
  round: 1,
  phase: "NIGHT",
  subphase: "NIGHT",
  actions,
  pack: [],
  pending: [],
  plagueReports: [],
  confirmed: 0,
  confirmTotal: 0,
});

describe("inCallOrder", () => {
  it("sorts the night actions by faction, then by the English role name, whatever the seats", () => {
    const o = night([act("LOOK", ["mia"], ["x"]), act("MAUL", ["wol"], ["y"]), act("BLOCK", ["ill"], ["z"])]);
    expect(inCallOrder(o, en).actions.map((a) => a.type)).toEqual(["MAUL", "LOOK", "BLOCK"]);
  });

  it("orders the victory stealers after the neutral roles, each faction alphabetical by the current language", () => {
    const o = night([act("CHARM", ["pip"], ["x"]), act("PLAGUE", ["pla"], ["y"]), act("SHOT", ["she"], ["z"]), act("INVESTIGATE", ["see"], ["w"]), act("PROTECT", ["kni"], ["v"]), act("MAUL", ["wol"], ["u"])]);
    const types = (lang: TranslateFn) => inCallOrder(o, lang).actions.map((a) => a.type);
    expect(types(en)).toEqual(["MAUL", "PROTECT", "INVESTIGATE", "SHOT", "PLAGUE", "CHARM"]);
    expect(types(itLang)).toEqual(["MAUL", "PROTECT", "SHOT", "INVESTIGATE", "PLAGUE", "CHARM"]);
  });

  it("does not mutate its input and leaves other subphases unchanged", () => {
    const o = night([act("LOOK", ["mia"]), act("BLOCK", ["ill"])]);
    const before = [...o.actions];
    inCallOrder(o, en);
    expect(o.actions).toEqual(before);
    const day = { ...o, subphase: "VOTE" as const };
    expect(inCallOrder(day, en)).toBe(day);
  });
});

describe("nightCalls", () => {
  const players = [
    player("ann", "SEER", 1),
    player("bob", "WOLF", 2),
    player("cid", "MEDIUM", 3),
  ];

  it("gives the same order with a dead seer as with a living one, and marks the seer dead", () => {
    const entries = [act("LOOK", ["cid"], ["bob"]), act("MAUL", ["bob"], ["ann"])];
    const alive = nightCalls(inCallOrder(night(entries), en), players, en);
    const dead = nightCalls(
      inCallOrder(night(entries), en),
      players.map((p) => (p.username === "ann" ? { ...p, dead: true } : p)),
      en,
    );
    expect(alive.map((c) => c.role)).toEqual(dead.map((c) => c.role));
    expect(dead).toContainEqual({ role: "SEER", player: "ann", dead: true });
    expect(alive).toContainEqual({ role: "SEER", player: "ann", dead: false });
  });

  it("lists a living medium without an entry on night 1 as not dead", () => {
    const rows = nightCalls(night([act("MAUL", ["bob"], ["ann"])]), players, en);
    expect(rows).toContainEqual({ role: "MEDIUM", player: "cid", dead: false });
  });

  it("gives the pack entry role null and no row for a dead wolf", () => {
    const rows = nightCalls(night([act("MAUL", ["bob"], ["ann"])]), [...players.slice(0, 2).map((p) => ({ ...p, dead: true })), ...players.slice(2)], en);
    expect(rows).toContainEqual({ role: null, index: 0 });
    expect(rows.some((c) => "player" in c && c.player === "bob")).toBe(false);
  });

  it("gives a RAGE entry the pack's row (role null)", () => {
    const rows = nightCalls(night([act("RAGE", ["bob"], ["ann", "cid"])]), players, en);
    expect(rows).toContainEqual({ role: null, index: 0 });
  });

  it("gives a dead explorer no row of his own: he is called with the pack", () => {
    const rows = nightCalls(night([act("MAUL", ["bob"], ["ann"])]), [...players, player("eve", "EXPLORER", 4, true)], en);
    expect(rows.some((c) => "player" in c && c.player === "eve")).toBe(false);
  });

  it("gives no extra rows outside NIGHT", () => {
    const o: Options = { ...night([act("LOOK", ["cid"], ["bob"])]), subphase: "EXTRA" };
    expect(nightCalls(o, players, en)).toEqual([{ role: "MEDIUM", index: 0 }]);
  });
});
