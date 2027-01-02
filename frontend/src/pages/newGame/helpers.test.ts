import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { addOne, arrowOffset, buildCreateBody, clampMinutes, moveItem, parseStep, prefillFrom, removeOne, sameCounts, seatIndexAt, stepProblem, swapAround, withForced, type Role, type SettingName } from "./helpers";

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

describe("swapAround", () => {
  it("swaps a middle seat with its neighbour", () => {
    expect(swapAround(["a", "b", "c", "d"], 1, 1)).toEqual(["a", "c", "b", "d"]);
    expect(swapAround(["a", "b", "c", "d"], 2, -1)).toEqual(["a", "c", "b", "d"]);
  });

  it("wraps from the last seat to the first, swapping only the two", () => {
    expect(swapAround(["a", "b", "c", "d"], 3, 1)).toEqual(["d", "b", "c", "a"]);
  });

  it("wraps from the first seat backwards to the last, swapping only the two", () => {
    expect(swapAround(["a", "b", "c", "d"], 0, -1)).toEqual(["d", "b", "c", "a"]);
  });

  it("does not change the input", () => {
    const list = ["a", "b", "c"];
    swapAround(list, 0, 1);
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

describe("arrowOffset", () => {
  it("puts the arrows inside the ring, anticlockwise one first", () => {
    expect(arrowOffset(0, -1)).toEqual({ left: -26, top: 70 }); // top seat: below it, left
    expect(arrowOffset(0, 1)).toEqual({ left: 26, top: 70 });
    expect(arrowOffset(90, 1)).toEqual({ left: -70, top: 26 }); // right seat: to its left, clockwise = down
    expect(arrowOffset(270, -1)).toEqual({ left: 70, top: 26 }); // left seat: to its right, anticlockwise = down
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

describe("stepProblem", () => {
  const five = ["A", "B", "C", "D", "E"];
  const base = { players: five, me: "Nick", counts: { WOLF: 5 }, settings: [] as SettingName[] };

  it("players: needs at least 5 players", () => {
    expect(stepProblem("players", { ...base, players: five.slice(0, 4) })).toEqual({ key: "newGame.block.minPlayers", params: { n: 5 } });
    expect(stepProblem("players", base)).toBeNull();
  });

  it("roles: needs at least one card per player, more cards are fine", () => {
    expect(stepProblem("roles", { ...base, counts: { WOLF: 4 } })).toEqual({ key: "newGame.block.fewCards", params: { cards: 4, players: 5 } });
    expect(stepProblem("roles", base)).toBeNull();
    expect(stepProblem("roles", { ...base, counts: { WOLF: 6 } })).toBeNull();
  });

  it("options: master seated only with MASTER_FREE", () => {
    expect(stepProblem("options", { ...base, me: "Nick" })).toBeNull();
    expect(stepProblem("options", { ...base, me: "Nick", settings: ["MASTER_FREE"] })).toEqual({ key: "newGame.block.masterFreeSeat" });
    expect(stepProblem("options", { ...base, players: [...five, "Nick"], settings: ["MASTER_FREE"] })).toBeNull();
    expect(stepProblem("options", { ...base, players: [...five, "Nick"] })).toEqual({ key: "newGame.block.masterSeated" });
  });

  it("summary: reports the first problem of any step", () => {
    const bad = { ...base, players: ["A"], counts: { WOLF: 0 } };
    expect(stepProblem("summary", bad)?.key).toBe("newGame.block.minPlayers");
    expect(stepProblem("summary", { ...base, counts: { WOLF: 2 } })?.key).toBe("newGame.block.fewCards");
    expect(stepProblem("summary", { ...base, settings: ["MASTER_FREE"] })?.key).toBe("newGame.block.masterFreeSeat");
    expect(stepProblem("summary", base)).toBeNull();
  });
});

describe("withForced", () => {
  const five = ["A", "B", "C", "D", "E"];

  it("adds LARGER_ROLE_NUMBER when the deck has more cards than players", () => {
    expect(withForced([], { WOLF: 6 }, five, "Nick")).toEqual(["LARGER_ROLE_NUMBER"]);
    expect(withForced(["MASTER_FREE"], { WOLF: 6 }, five, "Nick")).toEqual(["MASTER_FREE", "LARGER_ROLE_NUMBER"]);
  });

  it("leaves the settings alone when the cards equal the players", () => {
    const settings: SettingName[] = ["MASTER_FREE"];
    expect(withForced(settings, { WOLF: 5 }, five, "Nick")).toEqual(["MASTER_FREE"]);
  });

  it("returns the same array when LARGER_ROLE_NUMBER is already on", () => {
    const list: SettingName[] = ["LARGER_ROLE_NUMBER"];
    expect(withForced(list, { WOLF: 6 }, five, "Nick")).toBe(list);
  });

  it("forces MASTER_FREE when the creator is seated", () => {
    expect(withForced([], { WOLF: 5 }, [...five, "Nick"], "Nick")).toEqual(["MASTER_FREE"]);
  });

  it("does not force MASTER_FREE when the creator is not seated", () => {
    const list: SettingName[] = [];
    expect(withForced(list, { WOLF: 5 }, five, "Nick")).toBe(list);
  });

  it("returns the same array when MASTER_FREE is already on and seated", () => {
    const list: SettingName[] = ["MASTER_FREE"];
    expect(withForced(list, { WOLF: 5 }, [...five, "Nick"], "Nick")).toBe(list);
  });

  it("forces both LARGER_ROLE_NUMBER and MASTER_FREE together, without duplicates", () => {
    expect(withForced([], { WOLF: 7 }, [...five, "Nick"], "Nick")).toEqual(["LARGER_ROLE_NUMBER", "MASTER_FREE"]);
    expect(withForced(["MASTER_FREE", "LARGER_ROLE_NUMBER"], { WOLF: 7 }, [...five, "Nick"], "Nick")).toEqual(["MASTER_FREE", "LARGER_ROLE_NUMBER"]);
  });
});

describe("prefillFrom", () => {
  it("keeps seat order, deck, settings and timer, and builds the same create body", () => {
    const status = { settings: ["MASTER_FREE"], timerMinutes: 7 } as S["GameStatusResponse"];
    const seats = [
      { username: "Cara", seat: 2 },
      { username: "Aldo", seat: 0 },
      { username: "Bianca", seat: 1 },
    ] as S["GamePlayerResponse"][];
    const configuration = { deck: { WOLF: 1, FARMER: 2 } } as S["ConfigurationResponse"];

    const p = prefillFrom(status, seats, configuration);
    expect(p).toEqual({ players: ["Aldo", "Bianca", "Cara"], counts: { WOLF: 1, FARMER: 2 }, settings: ["MASTER_FREE"], timerMinutes: 7 });
    expect(buildCreateBody(p.players, p.counts, p.settings, { on: p.timerMinutes !== null, minutes: p.timerMinutes ?? 3 })).toEqual({
      players: ["Aldo", "Bianca", "Cara"],
      roles: { WOLF: 1, FARMER: 2 },
      settings: ["MASTER_FREE"],
      timerMinutes: 7,
    });
  });
});
