import { describe, expect, it } from "vitest";
import { isTappable, type SeatInfo } from "./GameTable";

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
