import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { roleNotes } from "./roleNotes";

type Mark = S["MarkResponse"];
type Player = S["GamePlayerResponse"];

const mark = (type: Mark["type"], target: string, owner: string | null = null): Mark => ({ type, target, owner, round: 1 });
const player = (username: string, seat: number, dead = false) => ({ username, seat, dead }) as unknown as Player;
const table = [player("ann", 1), player("bob", 2), player("carl", 3), player("dan", 4), player("eve", 5, true)];

describe("roleNotes charm", () => {
  it("the piper sees how many living players are charmed and who is free, in seat order", () => {
    const notes = roleNotes([mark("CHARMED", "carl", "ann"), mark("CHARMED", "bob", "ann")], null, table, "ann");
    expect(notes).toEqual([{ kind: "charmCount", done: 2, total: 3, free: ["dan"] }]);
  });

  it("the owner is not counted among the players to charm", () => {
    const notes = roleNotes([mark("CHARMED", "ann", "ann")], null, table, "ann");
    expect(notes).toEqual([{ kind: "charmCount", done: 0, total: 3, free: ["bob", "carl", "dan"] }]);
  });

  it("a dead charmed player is not counted", () => {
    const notes = roleNotes([mark("CHARMED", "eve", "ann")], null, table, "ann");
    expect(notes).toEqual([{ kind: "charmCount", done: 0, total: 3, free: ["bob", "carl", "dan"] }]);
  });

  it("a charmed player with only his own mark (no owner) is told so", () => {
    expect(roleNotes([mark("CHARMED", "bob")], null, table, "bob")).toEqual([{ kind: "youAreCharmed" }]);
  });

  it("no charm note when the charmed marks are not the viewer's", () => {
    expect(roleNotes([mark("CHARMED", "carl")], null, table, "bob")).toEqual([]);
  });
});

describe("roleNotes hunted, bet, points", () => {
  it("one note for each HUNTED and each BET mark", () => {
    expect(roleNotes([mark("HUNTED", "bob", "kim"), mark("BET", "carl"), mark("BET", "dan")], null, table, "kim")).toEqual([
      { kind: "hunted", name: "bob" },
      { kind: "bet", name: "carl" },
      { kind: "bet", name: "dan" },
    ]);
  });

  it("points with the POINT marks done, 0 included", () => {
    expect(roleNotes([], 2, table, "kim")).toEqual([{ kind: "points", done: 0, needed: 2 }]);
    expect(roleNotes([mark("POINT", "bob"), mark("POINT", "carl")], 3, table, "kim")).toEqual([{ kind: "points", done: 2, needed: 3 }]);
  });

  it("no points note when pointsNeeded is null", () => {
    expect(roleNotes([mark("POINT", "bob")], null, table, "kim")).toEqual([]);
  });

  it("no notes without marks", () => {
    expect(roleNotes([], null, table, "ann")).toEqual([]);
  });
});
