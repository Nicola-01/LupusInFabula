import { describe, expect, it } from "vitest";
import { duration } from "./helpers";

describe("duration", () => {
  it("formats minutes only under an hour", () => {
    expect(duration("2026-01-01T10:00:00Z", "2026-01-01T10:42:00Z")).toBe("42 min");
  });

  it("formats hours with zero-padded minutes", () => {
    expect(duration("2026-01-01T10:00:00Z", "2026-01-01T11:05:00Z")).toBe("1 h 05 min");
  });

  it("returns empty when end is before start", () => {
    expect(duration("2026-01-01T11:00:00Z", "2026-01-01T10:00:00Z")).toBe("");
  });

  it("returns empty for invalid dates", () => {
    expect(duration("not a date", "2026-01-01T10:00:00Z")).toBe("");
  });
});
