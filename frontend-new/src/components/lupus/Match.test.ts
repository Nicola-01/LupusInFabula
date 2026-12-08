import { describe, expect, it } from "vitest";
import { splitMatch } from "./Match";

describe("splitMatch", () => {
  it("splits around the first case-insensitive match", () => {
    expect(splitMatch("Nicola", "ni")).toEqual(["", "Ni", "cola"]);
    expect(splitMatch("smoketest", "TEST")).toEqual(["smoke", "test", ""]);
  });

  it("returns the whole text when there is no match or the query is empty", () => {
    expect(splitMatch("Nick", "x")).toEqual(["Nick", "", ""]);
    expect(splitMatch("Nick", "")).toEqual(["Nick", "", ""]);
  });
});
