// Pure geometry for the round table. Units are percent of the square stage (0..100), which is also the SVG viewBox.

export type Point = { x: number; y: number };

/** Distance of the seats from the centre, in percent of the stage. */
export const SEAT_RADIUS = 37;

/** Seat i of n, clockwise from the top. */
export function seatPos(i: number, n: number): Point {
  const a = -Math.PI / 2 + (i * 2 * Math.PI) / n;
  return { x: 50 + SEAT_RADIUS * Math.cos(a), y: 50 + SEAT_RADIUS * Math.sin(a) };
}

/** Average of the points: where a group of seats "points" from. */
export function centroid(points: Point[]): Point {
  const n = points.length;
  return { x: points.reduce((s, p) => s + p.x, 0) / n, y: points.reduce((s, p) => s + p.y, 0) / n };
}

type Quad = { x1: number; y1: number; cx: number; cy: number; x2: number; y2: number };

const at = (q: Quad, t: number): Point => {
  const u = 1 - t;
  return { x: u * u * q.x1 + 2 * u * t * q.cx + t * t * q.x2, y: u * u * q.y1 + 2 * u * t * q.cy + t * t * q.y2 };
};

/** Parameter t in [lo, hi] where the curve is `r` from `p`, by bisection; `rising`: the distance grows with t there. */
function crossing(q: Quad, p: Point, r: number, lo: number, hi: number, rising: boolean) {
  for (let k = 0; k < 30; k++) {
    const mid = (lo + hi) / 2;
    const d = Math.hypot(at(q, mid).x - p.x, at(q, mid).y - p.y);
    if (d < r === rising) lo = mid;
    else hi = mid;
  }
  return (lo + hi) / 2;
}

/**
 * Bent arrow a -> b: a quadratic curve whose control point sits `bend * distance` off the chord, on the side of the table
 * centre, or away from it when the chord passes within 12 units of the centre (the campfire); left of a -> b when it
 * passes right through it. So every arrow has the same arc shape whatever its length and does not bulge over the other
 * seats. The whole curve is shifted `lane` to the left (a -> b and b -> a run in mirror lanes), then cut where it
 * leaves the circle of radius `padA` around a and enters the one of radius `padB` around b: the returned curve is the
 * exact piece in between, so its ends follow the arc (the head points where the line arrives). If the two circles
 * overlap, it keeps the middle tenth of the curve.
 */
export function bentArrow(a: Point, b: Point, padA = 4, padB = padA, lane = 1.5, bend = 0.12): Quad {
  const dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy) || 1;
  const nx = -dy / d, ny = dx / d; // left of the direction a -> b
  // bulge towards the centre (off the other seats' names); a chord that passes near the centre (the campfire, < 12 units) bulges away from it
  const toCentre = nx * (50 - (a.x + b.x) / 2) + ny * (50 - (a.y + b.y) / 2);
  const near = Math.abs(toCentre) < 12;
  const side = near ? (toCentre > 0 ? -1 : 1) : toCentre >= 0 ? 1 : -1;
  const off = lane + side * bend * d;
  const q = { x1: a.x + nx * lane, y1: a.y + ny * lane, cx: (a.x + b.x) / 2 + nx * off, cy: (a.y + b.y) / 2 + ny * off, x2: b.x + nx * lane, y2: b.y + ny * lane };
  let t0 = crossing(q, a, padA, 0, 0.5, true);
  let t1 = crossing(q, b, padB, 0.5, 1, false);
  if (t1 - t0 < 0.1) [t0, t1] = [0.45, 0.55];
  // de Casteljau: the piece [t0, t1] is again a quadratic, with its control on the tangent at t0.
  const s = at(q, t0), e = at(q, t1), k = t1 - t0;
  const tx = 2 * (1 - t0) * (q.cx - q.x1) + 2 * t0 * (q.x2 - q.cx);
  const ty = 2 * (1 - t0) * (q.cy - q.y1) + 2 * t0 * (q.y2 - q.cy);
  return { x1: s.x, y1: s.y, cx: s.x + (k / 2) * tx, cy: s.y + (k / 2) * ty, x2: e.x, y2: e.y };
}
