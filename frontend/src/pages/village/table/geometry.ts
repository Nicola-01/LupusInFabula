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

export type Quad = { x1: number; y1: number; cx: number; cy: number; x2: number; y2: number };

const at = (q: Quad, t: number): Point => {
  const u = 1 - t;
  return { x: u * u * q.x1 + 2 * u * t * q.cx + t * t * q.x2, y: u * u * q.y1 + 2 * u * t * q.cy + t * t * q.y2 };
};

/** Derivative of the curve at t. */
const slope = (q: Quad, t: number): Point => ({
  x: 2 * (1 - t) * (q.cx - q.x1) + 2 * t * (q.x2 - q.cx),
  y: 2 * (1 - t) * (q.cy - q.y1) + 2 * t * (q.y2 - q.cy),
});

/** A point of a quadratic at t, and its direction there (footprints, the disc in the middle of an arrow). */
export const quadAt = (q: Quad, t: number): { p: Point; d: Point } => ({ p: at(q, t), d: slope(q, t) });

/**
 * Every arrow is drawn as SEGMENTS cubics, listed as start, then control, control, end of each: CSS animates `d` only
 * between paths with the same commands, so a round loop and a bent arrow must share them. Three keep the loop round.
 */
const SEGMENTS = 3;

/** One curve as SEGMENTS cubics, from its point and its derivative at t in [0, 1] (Hermite form; exact for a quadratic). */
function cubics(point: (t: number) => Point, velocity: (t: number) => Point, handle = 1 / (3 * SEGMENTS)): Point[] {
  const out = [point(0)];
  for (let i = 0; i < SEGMENTS; i++) {
    const t0 = i / SEGMENTS, t1 = (i + 1) / SEGMENTS;
    const s = point(t0), e = point(t1), v0 = velocity(t0), v1 = velocity(t1);
    out.push({ x: s.x + handle * v0.x, y: s.y + handle * v0.y }, { x: e.x - handle * v1.x, y: e.y - handle * v1.y }, e);
  }
  return out;
}

/** The same curve as cubics (see SEGMENTS). */
export const quadCubics = (q: Quad) => cubics((t) => at(q, t), (t) => slope(q, t));

/** The curve shrunk to `k` of its size around its start: the stub a new arrow grows from. */
export const shrink = (points: Point[], k: number): Point[] =>
  points.map((p) => ({ x: points[0].x + k * (p.x - points[0].x), y: points[0].y + k * (p.y - points[0].y) }));

/** SVG path data of a list of cubics. */
export const pathData = ([start, ...rest]: Point[]) => `M${start.x} ${start.y} C${rest.map((p) => `${p.x} ${p.y}`).join(" ")}`;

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
 * Arrow from a seat to itself: a round loop towards the table centre, as cubics along a large arc of radius r. It runs from
 * left to right on the screen. Towards the bottom it starts further out, below the seat's name and card.
 */
export function selfLoop(p: Point, pad = 4): Point[] {
  const a = Math.atan2(50 - p.y, 50 - p.x), ux = Math.cos(a), uy = Math.sin(a);
  const out = pad * (0.75 + 0.55 * Math.max(0, uy)), half = 0.65 * pad, r = 0.72 * pad;
  const far = out + Math.sqrt(r * r - half * half); // the ends are `out` from the seat and 2 * half apart, the arc centre is behind them
  const c = { x: p.x + far * ux, y: p.y + far * uy };
  // angles around c: the middle of the arc is at `a`, the opening faces the seat; clockwise when that goes left to right
  const reach = (Math.PI - Math.asin(half / r)) * (uy > 1e-6 ? -1 : 1), turn = 2 * reach;
  const angle = (t: number) => a - reach + t * turn;
  return cubics(
    (t) => ({ x: c.x + r * Math.cos(angle(t)), y: c.y + r * Math.sin(angle(t)) }),
    (t) => ({ x: -r * turn * Math.sin(angle(t)), y: r * turn * Math.cos(angle(t)) }),
    (4 / 3) * Math.tan(turn / SEGMENTS / 4) / turn, // the usual handle for a circle
  );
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
  const v = slope(q, t0);
  return { x1: s.x, y1: s.y, cx: s.x + (k / 2) * v.x, cy: s.y + (k / 2) * v.y, x2: e.x, y2: e.y };
}

/**
 * A seat's token next to its host's seat, towards the centre: `d` away (13 to 20 units, from the token size), turned 25
 * degrees to the side that goes up (left when level), like the mockup. `k` of `n` guests of one host alternate sides,
 * so two of them do not overlap.
 */
export function besideHost(host: Point, pad: number, k = 0, n = 1): Point {
  const d = Math.min(20, Math.max(13, 2.6 * pad));
  const dl = Math.hypot(50 - host.x, 50 - host.y) || 1;
  const ux = (50 - host.x) / dl, uy = (50 - host.y) / dl;
  const turn = (sign: number): Point => {
    const a = (sign * 25 * Math.PI) / 180, c = Math.cos(a), s = Math.sin(a);
    return { x: ux * c - uy * s, y: ux * s + uy * c };
  };
  const [left, right] = [turn(-1), turn(1)];
  // the side that goes up (smaller y); level: the one on the left (smaller x)
  let side = left.y < right.y || (left.y === right.y && left.x < right.x) ? left : right;
  if (n > 1 && k % 2 === 1) side = side === left ? right : left;
  return { x: host.x + side.x * d, y: host.y + side.y * d };
}
