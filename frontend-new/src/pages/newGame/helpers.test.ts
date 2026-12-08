import { describe, expect, it } from "vitest";
import { addOne, buildCreateBody, clampMinutes, moveItem, parseStep, removeOne, sameCounts, seatIndexAt, type Role } from "./helpers";

const wolf = { name: "WOLF", minNumber: 1, maxNumber: 2 } as Role;
const mason = { name: "MASON", minNumber: 2, maxNumber: 3 } as Role;

describe("moveItem", () => {
  it("moves an item and shifts the others", () => {
    expect(moveItem(["a", "b", "c", "d"], 0, 2)).toEqual(["b", "c", "a", "d"]);
    expect(moveItem(["a", "b", "c", "d"], 3, 0)).toEqual(["d", "a", "b", "c"]);
  });

  it("returns the same array when nothing moves or an index is out of range", () => {
    const list = ["a", "b"];
    expect(moveItem(list, 1, 1)).toBe(list);
    expect(moveItem(list, -1, 0)).toBe(list);
    expect(moveItem(list, 0, 2)).toBe(list);
  });

  it("does not change the input", () => {
    const list = ["a", "b", "c"];
    moveItem(list, 0, 1);
    expect(list).toEqual(["a", "b", "c"]);
  });
});

describe("seatIndexAt", () => {
  it("maps the four compass points of a 4-seat ring clockwise from the top", () => {
    expect(seatIndexAt(0, -10, 4)).toBe(0); // top
    expect(seatIndexAt(10, 0, 4)).toBe(1); // right
    expect(seatIndexAt(0, 10, 4)).toBe(2); // bottom
    expect(seatIndexAt(-10, 0, 4)).toBe(3); // left
  });

  it("never returns an index outside the ring", () => {
    expect(seatIndexAt(-0.001, -10, 5)).toBe(0);
  });
});

describe("clampMinutes", () => {
  it("keeps the value between 1 and 30", () => {
    expect(clampMinutes(0)).toBe(1);
    expect(clampMinutes(45)).toBe(30);
    expect(clampMinutes(12.4)).toBe(12);
    expect(clampMinutes(Number.NaN)).toBe(1);
  });
});

describe("parseStep", () => {
  it("accepts the four step names and falls back to players", () => {
    expect(parseStep("roles")).toBe("roles");
    expect(parseStep("summary")).toBe("summary");
    expect(parseStep("bogus")).toBe("players");
    expect(parseStep(null)).toBe("players");
  });
});

describe("sameCounts", () => {
  it("ignores zero counts", () => {
    expect(sameCounts({ WOLF: 2, FARMER: 0 }, { WOLF: 2 })).toBe(true);
    expect(sameCounts({ WOLF: 2 }, { WOLF: 1 })).toBe(false);
  });
});

describe("buildCreateBody", () => {
  it("sends seat order, non-zero roles and no timerMinutes when the timer is off", () => {
    const body = buildCreateBody(["Aldo", "Bianca"], { WOLF: 1, FARMER: 0 }, ["MASTER_FREE"], { on: false, minutes: 9 });
    expect(body).toEqual({ players: ["Aldo", "Bianca"], roles: { WOLF: 1 }, settings: ["MASTER_FREE"] });
    expect(body).not.toHaveProperty("timerMinutes");
  });

  it("sends the minutes when the timer is on", () => {
    expect(buildCreateBody([], {}, [], { on: true, minutes: 7 }).timerMinutes).toBe(7);
  });

  it("clamps the minutes to 1-30 when the timer is on", () => {
    expect(buildCreateBody([], {}, [], { on: true, minutes: 99 }).timerMinutes).toBe(30);
    expect(buildCreateBody([], {}, [], { on: true, minutes: 0 }).timerMinutes).toBe(1);
  });
});

describe("addOne / removeOne", () => {
  it("adds up to the role maximum and removes down to zero", () => {
    const full = addOne({ WOLF: 2 }, wolf);
    expect(full).toEqual({ WOLF: 2 });
    expect(addOne({}, wolf)).toEqual({ WOLF: 1 });
    expect(removeOne({ WOLF: 1 }, wolf)).toEqual({ WOLF: 0 });
    expect(removeOne({}, wolf)).toEqual({ WOLF: 0 });
  });

  it("adds a role with a minimum straight to the minimum, then one by one up to the maximum", () => {
    expect(addOne({}, mason)).toEqual({ MASON: 2 });
    expect(addOne({ MASON: 2 }, mason)).toEqual({ MASON: 3 });
    expect(addOne({ MASON: 3 }, mason)).toEqual({ MASON: 3 });
  });

  it("removes a role with a minimum down to zero, never to one", () => {
    expect(removeOne({ MASON: 3 }, mason)).toEqual({ MASON: 2 });
    expect(removeOne({ MASON: 2 }, mason)).toEqual({ MASON: 0 });
  });
});
