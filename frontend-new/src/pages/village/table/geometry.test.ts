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

const dist = (p: { x: number; y: number }, q: { x: number; y: number }) => Math.hypot(p.x - q.x, p.y - q.y);
// Point at t of the returned quadratic.
const on = (s: ReturnType<typeof bentArrow>, t: number) => ({
  x: (1 - t) ** 2 * s.x1 + 2 * (1 - t) * t * s.cx + t * t * s.x2,
  y: (1 - t) ** 2 * s.y1 + 2 * (1 - t) * t * s.cy + t * t * s.y2,
});

describe("bentArrow", () => {
  it("starts and ends on the circles of radius pad around the two centres", () => {
    const a = seatPos(0, 13), b = seatPos(6, 13);
    const s = bentArrow(a, b, 4, 5);
    close(dist({ x: s.x1, y: s.y1 }, a), 4);
    close(dist({ x: s.x2, y: s.y2 }, b), 5);
  });

  it("keeps the trimmed piece on the original arc (control on both end tangents)", () => {
    const a = { x: 0, y: 0 }, b = { x: 100, y: 0 };
    const full = bentArrow(a, b, 0, 0, 0, 0.1);
    const cut = bentArrow(a, b, 20, 20, 0, 0.1);
    // the cut ends lie on the full curve: its y at their x matches
    for (const p of [{ x: cut.x1, y: cut.y1 }, { x: cut.x2, y: cut.y2 }, on(cut, 0.5)]) {
      const t = p.x / 100; // full curve is symmetric with x linear in t here (cx = 50)
      close(on(full, t).y, p.y);
    }
    expect(cut.y1).toBeGreaterThan(0); // tilted towards the bend
  });

  it("bends proportionally to the distance", () => {
    const short = bentArrow({ x: 0, y: 0 }, { x: 20, y: 0 }, 0, 0, 0, 0.1);
    const long = bentArrow({ x: 0, y: 0 }, { x: 60, y: 0 }, 0, 0, 0, 0.1);
    close(short.cy, 2);
    close(long.cy, 6);
  });

  it("leaves a real arc between neighbouring seats", () => {
    const a = seatPos(0, 13), b = seatPos(1, 13);
    for (const pad of [3.9, 7.4]) { // token + gap at 620px and 340px
      const s = bentArrow(a, b, pad, pad + 0.44);
      const len = dist({ x: s.x1, y: s.y1 }, { x: s.x2, y: s.y2 });
      expect(len).toBeGreaterThan(17.7 - 2 * pad - 1.5);
      expect(dist({ x: s.x1, y: s.y1 }, a)).toBeCloseTo(pad, 6);
    }
  });

  it("puts an arrow and its reverse in separate lanes bulging the same way", () => {
    const ab = bentArrow({ x: 30, y: 10 }, { x: 70, y: 10 });
    const ba = bentArrow({ x: 70, y: 10 }, { x: 30, y: 10 });
    expect(ab.cy).toBeGreaterThan(10); // towards the centre, which is below
    expect(ba.cy).toBeGreaterThan(10);
    expect(Math.abs(ab.y1 - ba.y2)).toBeGreaterThan(1); // the lanes differ
  });

  it("bulges towards the centre", () => {
    const a = seatPos(0, 13), b = seatPos(1, 13);
    const s = bentArrow(a, b, 0, 0);
    const mid = { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
    const ctrl = { x: s.cx, y: s.cy };
    expect(dist(ctrl, { x: 50, y: 50 })).toBeLessThan(dist(mid, { x: 50, y: 50 }));
  });

  it("keeps the left side for a chord through the centre", () => {
    const s = bentArrow({ x: 50, y: 10 }, { x: 50, y: 90 });
    expect(s.cx).toBeLessThan(50);
  });

  it("bulges away from the centre for a chord passing near it", () => {
    // chord at y=42, centre below at y=50: the arc goes up, away from the campfire
    const s = bentArrow({ x: 10, y: 42 }, { x: 90, y: 42 }, 0, 0);
    expect(s.cy).toBeLessThan(42);
  });

  it("does not divide by zero for identical points", () => {
    const s = bentArrow({ x: 5, y: 5 }, { x: 5, y: 5 });
    expect(Number.isFinite(s.x1) && Number.isFinite(s.x2) && Number.isFinite(s.cx)).toBe(true);
  });
});
