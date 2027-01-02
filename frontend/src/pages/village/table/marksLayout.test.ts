import { describe, expect, it } from "vitest";
import { BOX, type Box } from "./marksLayout";

const overlaps = (a: Box, b: Box) => a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;

describe("seat marks layout", () => {
  // the mask is drawn over the role card on purpose, so it is not in this list
  const apart = ["charm", "coin", "gavel", "points", "watched", "vote", "name"] as const;
  it("no two of them overlap", () => {
    for (let i = 0; i < apart.length; i++)
      for (let j = i + 1; j < apart.length; j++) expect([apart[i], apart[j], overlaps(BOX[apart[i]], BOX[apart[j]])]).toEqual([apart[i], apart[j], false]);
  });

  it("the mask does not cover the watch disc", () => {
    expect(overlaps(BOX.mask, BOX.watched)).toBe(false);
  });
});
