import { beforeEach, describe, expect, it } from "vitest";
import type { SeatInfo } from "./GameTable";
import { rememberTable, tableId, wasAlive, wasClean } from "./plagueMemory";

const seat = (username: string, extra: Partial<SeatInfo> = {}): SeatInfo => ({ username, dead: false, role: null, ...extra });

describe("plagueMemory", () => {
  // the module keeps the last table: each test starts by showing a fresh one
  beforeEach(() => rememberTable([seat("a"), seat("b")]));

  it("tableId joins the usernames in seat order", () => {
    expect(tableId([seat("a"), seat("b")])).toBe("a,b");
  });

  it("knows the seats of the table last shown", () => {
    rememberTable([seat("a"), seat("b", { dead: true }), seat("c", { anointed: true })]);
    const table = tableId([seat("a"), seat("b"), seat("c")]);
    expect(wasAlive("a", table)).toBe(true);
    expect(wasAlive("b", table)).toBe(false);
    expect(wasAlive("zed", table)).toBe(false);
  });

  it("wasClean is alive and not anointed", () => {
    rememberTable([seat("a"), seat("c", { anointed: true }), seat("d", { dead: true })]);
    const table = tableId([seat("a"), seat("c"), seat("d")]);
    expect(wasClean("a", table)).toBe(true);
    expect(wasClean("c", table)).toBe(false);
    expect(wasClean("d", table)).toBe(false);
  });

  it("answers nothing for another table", () => {
    expect(wasAlive("a", "x,y")).toBe(false);
    expect(wasClean("a", "x,y")).toBe(false);
  });
});
