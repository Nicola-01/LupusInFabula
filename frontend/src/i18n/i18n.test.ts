import { describe, expect, it as test } from "vitest";
import { en } from "./en";
import { it } from "./it";
import { formatDay } from "./format";
import { plural } from "./plural";
import type { TranslateFn } from "./context";
import { interpolate, translate } from "./translate";

describe("interpolate", () => {
  test("replaces {name} placeholders", () => {
    expect(interpolate("{n} players, {who}", { n: 7, who: "Nick" })).toBe("7 players, Nick");
  });

  test("keeps placeholders without a value", () => {
    expect(interpolate("Hi {name}", {})).toBe("Hi {name}");
    expect(interpolate("no vars")).toBe("no vars");
  });
});

describe("translate", () => {
  test("uses the dictionary of the requested language", () => {
    expect(translate("it", "phase.NIGHT")).toBe("Notte");
    expect(translate("en", "phase.NIGHT")).toBe("Night");
  });

  test("falls back to the key when missing from the dictionaries", () => {
    expect(translate("it", "missing.key" as never)).toBe("missing.key");
  });
});

describe("dictionaries", () => {
  test("every en key exists in it with a non-empty string", () => {
    for (const key of Object.keys(en) as (keyof typeof en)[]) {
      expect(typeof it[key], key).toBe("string");
      expect(it[key].length, key).toBeGreaterThan(0);
    }
  });
});

describe("formatDay", () => {
  test("keeps the calendar day for YYYY-MM-DD (no UTC shift)", () => {
    expect(formatDay("2026-03-01", "en")).toMatch(/^1 Mar 2026$/i);
    expect(formatDay("2026-03-01", "it")).toMatch(/^1 mar 2026$/i);
  });

  test("returns empty string for null or invalid input", () => {
    expect(formatDay(null, "it")).toBe("");
    expect(formatDay("not-a-day", "it")).toBe("");
  });
});

describe("plural", () => {
  const tEn: TranslateFn = (key, vars) => translate("en", key, vars);
  const tIt: TranslateFn = (key, vars) => translate("it", key, vars);

  test("uses .one only for 1 and .other for every other number", () => {
    expect(plural(tEn, "newGame.player", 1)).toBe("1 player");
    expect(plural(tEn, "newGame.player", 0)).toBe("0 players");
    expect(plural(tEn, "newGame.player", 5)).toBe("5 players");
    expect(plural(tIt, "newGame.player", 1)).toBe("1 giocatore");
    expect(plural(tIt, "newGame.player", 2)).toBe("2 giocatori");
  });
});
