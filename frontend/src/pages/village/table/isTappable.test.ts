import { describe, expect, it } from "vitest";
import { type Arrow, inFixedOrder, isTappable, type SeatInfo } from "./GameTable";

const deadSeat: SeatInfo = { username: "a", dead: true, role: null };
const onTap = () => {};

describe("isTappable", () => {
  it("a dead seat listed as actor is tappable", () => {
    expect(isTappable(deadSeat, onTap, ["a"], undefined)).toBe(true);
  });

  it("a dead seat not listed as actor, with empty targets, is not tappable", () => {
    expect(isTappable(deadSeat, onTap, [], [])).toBe(false);
  });

  it("without onTap nothing is tappable", () => {
    expect(isTappable(deadSeat, undefined, ["a"], undefined)).toBe(false);
  });
});

describe("inFixedOrder", () => {
  const arrow = (from: string, to: string): Arrow => ({ from, to, tone: "ink" });

  it("gives the same order whatever the order of the votes, and keeps the order of two arrows from one seat", () => {
    const [a, b, c1, c2] = [arrow("a", "x"), arrow("b", "x"), arrow("c", "y"), arrow("c", "x")];
    expect(inFixedOrder([c1, b, c2, a])).toEqual([a, b, c1, c2]);
    expect(inFixedOrder([a, c1, c2, b])).toEqual([a, b, c1, c2]);
  });
});
