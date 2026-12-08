// Pure geometry for the round table. Units are percent of the square stage (0..100), which is also the SVG viewBox.

export type Point = { x: number; y: number };

/** Distance of the seats from the centre, in percent of the stage. */
export const SEAT_RADIUS = 37;

/** Seat i of n, clockwise from the top. */
export function seatPos(i: number, n: number): Point {
  const a = -Math.PI / 2 + (i * 2 * Math.PI) / n;
  return { x: 50 + SEAT_RADIUS * Math.cos(a), y: 50 + SEAT_RADIUS * Math.sin(a) };
}

/** The point `distance` further from the centre than `p`, on the same ray (used to put the revealed cards outside the seats). */
export function outwardFrom(p: Point, distance: number): Point {
  const dx = p.x - 50, dy = p.y - 50, d = Math.hypot(dx, dy) || 1;
  return { x: p.x + (dx / d) * distance, y: p.y + (dy / d) * distance };
}

/** Average of the points: where a group of seats "points" from. */
export function centroid(points: Point[]): Point {
  const n = points.length;
  return { x: points.reduce((s, p) => s + p.x, 0) / n, y: points.reduce((s, p) => s + p.y, 0) / n };
}

/**
 * Bent arrow a -> b: both ends trimmed by `pad` (token edges), shifted sideways by `lane`, and the control
 * point by `lane + bend`. a -> b and b -> a run in two mirror lanes between the same two seats.
 */
export function bentArrow(a: Point, b: Point, pad = 7, lane = 1.5, bend = 4) {
  const dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy) || 1;
  const ux = dx / d, uy = dy / d;
  const nx = -uy, ny = ux; // left of the direction a -> b
  return {
    x1: a.x + ux * pad + nx * lane,
    y1: a.y + uy * pad + ny * lane,
    cx: (a.x + b.x) / 2 + nx * (lane + bend),
    cy: (a.y + b.y) / 2 + ny * (lane + bend),
    x2: b.x - ux * pad + nx * lane,
    y2: b.y - uy * pad + ny * lane,
  };
}
