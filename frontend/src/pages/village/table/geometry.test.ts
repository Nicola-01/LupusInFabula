import { describe, expect, it } from "vitest";
import { besideHost, bentArrow, centroid, pathData, type Point, quadAt, quadCubics, SEAT_RADIUS, selfLoop, seatPos, shrink } from "./geometry";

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

// Point at t of cubic number i of a list of cubics.
const onCubic = (c: Point[], i: number, t: number): Point => {
  const [p0, p1, p2, p3] = c.slice(3 * i, 3 * i + 4), u = 1 - t;
  const mix = (k: "x" | "y") => u ** 3 * p0[k] + 3 * u * u * t * p1[k] + 3 * u * t * t * p2[k] + t ** 3 * p3[k];
  return { x: mix("x"), y: mix("y") };
};

describe("quadCubics", () => {
  it("draws exactly the quadratic, with the same ends and the same end tangent", () => {
    for (let j = 1; j < 8; j++) {
      const q = bentArrow(seatPos(0, 8), seatPos(j, 8), 4, 5);
      const c = quadCubics(q);
      for (let i = 0; i < 3; i++) for (const t of [0, 0.3, 0.7, 1]) expect(dist(onCubic(c, i, t), on(q, (i + t) / 3))).toBeLessThan(1e-9);
      close(Math.atan2(c[9].y - c[8].y, c[9].x - c[8].x), Math.atan2(q.y2 - q.cy, q.x2 - q.cx));
    }
  });
});

describe("pathData", () => {
  it("has the same commands for an arrow, a loop and their stubs, so CSS can animate between them", () => {
    const arrow = quadCubics(bentArrow(seatPos(0, 8), seatPos(3, 8))), loop = selfLoop(seatPos(0, 8));
    const shape = (p: Point[]) => pathData(p).replace(/-?[\d.]+(e-?\d+)?/g, "n");
    expect(shape(arrow)).toBe(`Mn n C${Array(9).fill("n n").join(" ")}`);
    for (const p of [loop, shrink(arrow, 0.05), shrink(loop, 0.05)]) expect(shape(p)).toBe(shape(arrow));
  });
});

describe("shrink", () => {
  it("keeps the start and scales the rest towards it", () => {
    expect(shrink([{ x: 10, y: 10 }, { x: 30, y: 50 }], 0.5)).toEqual([{ x: 10, y: 10 }, { x: 20, y: 30 }]);
  });
});

// Centre of the SVG arc from its ends, radius and flags (SVG implementation notes F.6.5, no rotation).
function arcCentre(s: Point, e: Point, r: number, large: 0 | 1, sweep: 0 | 1): Point {
  const x1p = (s.x - e.x) / 2, y1p = (s.y - e.y) / 2;
  const k = Math.sqrt((r * r - x1p * x1p - y1p * y1p) / (x1p * x1p + y1p * y1p)) * (large !== sweep ? 1 : -1);
  return { x: k * y1p + (s.x + e.x) / 2, y: -k * x1p + (s.y + e.y) / 2 };
}

describe("selfLoop", () => {
  it("for every seat: from is left of to, the ends are 1.3 * pad apart, the arc centre is towards the table centre and further out than the ends, inside the stage", () => {
    for (const n of [5, 6, 20]) {
      for (let i = 0; i < n; i++) {
        for (const pad of [5, 9]) {
          const p = seatPos(i, n);
          const l = selfLoop(p, pad);
          const from = l[0], to = l[9], r = 0.72 * pad, sweep = p.y < 50 - 1e-6 ? 0 : 1;
          expect(from.x).toBeLessThanOrEqual(to.x + 1e-6);
          close(dist(from, to), 2 * 0.65 * pad);
          const c = arcCentre(from, to, r, 1, sweep);
          for (let i = 0; i < 3; i++) for (const t of [0, 0.2, 0.5, 0.8, 1]) expect(Math.abs(dist(onCubic(l, i, t), c) - r)).toBeLessThan(0.01);
          // the head follows the circle: the end tangent is perpendicular to the radius
          close((to.x - l[8].x) * (to.x - c.x) + (to.y - l[8].y) * (to.y - c.y), 0);
          const mid = { x: (from.x + to.x) / 2, y: (from.y + to.y) / 2 };
          expect((c.x - mid.x) * (50 - p.x) + (c.y - mid.y) * (50 - p.y)).toBeGreaterThan(0);
          expect(dist(c, p)).toBeGreaterThan(dist(from, p));
          expect(dist(c, p)).toBeGreaterThan(dist(to, p));
          for (let k = 0; k < 64; k++) {
            const a = (2 * Math.PI * k) / 64;
            const x = c.x + r * Math.cos(a), y = c.y + r * Math.sin(a);
            expect(x).toBeGreaterThanOrEqual(0);
            expect(x).toBeLessThanOrEqual(100);
            expect(y).toBeGreaterThanOrEqual(0);
            expect(y).toBeLessThanOrEqual(100);
          }
        }
      }
    }
  });

  it("top seat: starts lower-left, ends lower-right, passes below", () => {
    const p = seatPos(0, 5);
    const l = selfLoop(p, 5);
    expect(l[0].x).toBeLessThan(p.x);
    expect(l[9].x).toBeGreaterThan(p.x);
    expect(l[0].y).toBeGreaterThan(p.y);
    expect(l[9].y).toBeGreaterThan(p.y);
    expect(onCubic(l, 1, 0.5).y).toBeGreaterThan(l[0].y);
  });

  it("bottom seat: starts upper-left, ends upper-right, passes above", () => {
    const p = seatPos(3, 6); // the seat at the bottom of a six-seat table
    const l = selfLoop(p, 5);
    expect(l[0].x).toBeLessThan(p.x);
    expect(l[9].x).toBeGreaterThan(p.x);
    expect(l[0].y).toBeLessThan(p.y);
    expect(l[9].y).toBeLessThan(p.y);
    expect(onCubic(l, 1, 0.5).y).toBeLessThan(l[0].y);
  });
});

describe("besideHost", () => {
  it("is about 13 units from the host, towards the centre, inside the table", () => {
    const host = seatPos(0, 10);
    const p = besideHost(host, 4.8);
    close(Math.hypot(p.x - host.x, p.y - host.y), 13);
    expect(Math.hypot(p.x - 50, p.y - 50)).toBeLessThan(Math.hypot(host.x - 50, host.y - 50));
    expect(Math.hypot(p.x - 50, p.y - 50)).toBeLessThan(SEAT_RADIUS);
  });

  it("keeps two guests of one host at least 7 units apart", () => {
    const host = seatPos(3, 10);
    const a = besideHost(host, 4.8, 0, 2), b = besideHost(host, 4.8, 1, 2);
    expect(Math.hypot(a.x - b.x, a.y - b.y)).toBeGreaterThanOrEqual(7);
  });

  it("goes to the side that goes up", () => {
    const host = seatPos(4, 10); // lower right of the table
    expect(besideHost(host, 4.8).y).toBeLessThan(host.y);
  });
});

describe("quadAt", () => {
  it("gives the middle of a quadratic and its direction", () => {
    const q = { x1: 0, y1: 0, cx: 50, cy: 0, x2: 100, y2: 0 };
    const { p, d } = quadAt(q, 0.5);
    close(p.x, 50);
    close(p.y, 0);
    close(d.y, 0);
    expect(d.x).toBeGreaterThan(0);
  });
});
