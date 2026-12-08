import { describe, expect, it } from "vitest";
import { inkOn } from "./UserToken";

describe("inkOn", () => {
  it("uses the dark ink on light backgrounds", () => {
    expect(inkOn("#ffffff")).toBe("#1d1a16");
    expect(inkOn("#ffeb3b")).toBe("#1d1a16");
  });

  it("uses the light ink on dark backgrounds", () => {
    expect(inkOn("#000000")).toBe("#fbf6ea");
    expect(inkOn("#3d5a2a")).toBe("#fbf6ea");
  });
});
