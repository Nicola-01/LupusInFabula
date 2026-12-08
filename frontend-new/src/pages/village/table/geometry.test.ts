import { describe, expect, it } from "vitest";
import { bentArrow, centroid, SEAT_RADIUS, seatPos } from "./geometry";

const close = (a: number, b: number) => expect(a).toBeCloseTo(b, 6);

describe("seatPos", () => {
  it("puts seat 0 at the top and goes clockwise", () => {
    const top = seatPos(0, 4);
    close(top.x, 50);
    close(top.y, 50 - SEAT_RADIUS);
    const right = seatPos(1, 4);
    close(right.x, 50 + SEAT_RADIUS);
    close(right.y, 50);
  });

  it("keeps every seat on the circle", () => {
    for (let i = 0; i < 9; i++) {
      const p = seatPos(i, 9);
      close(Math.hypot(p.x - 50, p.y - 50), SEAT_RADIUS);
    }
  });
});

describe("centroid", () => {
  it("averages the points", () => {
    expect(centroid([{ x: 0, y: 0 }, { x: 10, y: 20 }])).toEqual({ x: 5, y: 10 });
  });
});

describe("bentArrow", () => {
  it("trims both ends by the same pad and shifts them into a side lane", () => {
    const s = bentArrow({ x: 0, y: 0 }, { x: 100, y: 0 }, 6, 2, 1);
    close(s.x1, 6);
    close(s.x2, 94);
    close(s.y1, 2);
    close(s.y2, 2);
    close(s.cy, 3);
  });

  it("puts an arrow and its reverse in mirror lanes over the same span", () => {
    const ab = bentArrow({ x: 30, y: 10 }, { x: 70, y: 10 });
    const ba = bentArrow({ x: 70, y: 10 }, { x: 30, y: 10 });
    close(ab.x1, ba.x2);
    close(ab.x2, ba.x1);
    close(ab.y1 - 10, -(ba.y1 - 10));
    close(ab.cy - 10, -(ba.cy - 10));
  });

  it("does not divide by zero for identical points", () => {
    const s = bentArrow({ x: 5, y: 5 }, { x: 5, y: 5 });
    expect(Number.isFinite(s.x1) && Number.isFinite(s.x2)).toBe(true);
  });
});
