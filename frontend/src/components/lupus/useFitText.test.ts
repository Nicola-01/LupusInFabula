import { describe, expect, it } from "vitest";
import { fitSize } from "./useFitText";

describe("fitSize", () => {
  it("returns the largest size that fits", () => {
    expect(fitSize((px) => px <= 13, 8, 20)).toBe(13);
  });

  it("returns min when nothing fits", () => {
    expect(fitSize(() => false, 8, 20)).toBe(8);
  });

  it("returns max when everything fits", () => {
    expect(fitSize(() => true, 8, 20)).toBe(20);
  });
});
