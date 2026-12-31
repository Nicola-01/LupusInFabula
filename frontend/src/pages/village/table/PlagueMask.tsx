import type { CSSProperties } from "react";

/** The plague smoke behind an anointed seat: four puffs, each with its own start delay and drift (--dx). Decorative. */
const PUFFS: [number, number, number, string, string, string][] = [
  [34, 44, 8, "#7fa83a", "0s", "-4px"],
  [47, 51, 10, "#5d8030", "-0.9s", "6px"],
  [60, 46, 12, "#a3bd55", "-1.8s", "-8px"],
  [39, 53, 8, "#7fa83a", "-2.7s", "10px"],
];

export function PlagueSmoke() {
  return (
    <svg className="tbl-plague" viewBox="0 0 100 100" aria-hidden="true">
      {PUFFS.map(([cx, cy, r, fill, delay, dx], i) => (
        <circle
          key={i}
          className="tbl-plague-smoke"
          cx={cx}
          cy={cy}
          r={r}
          fill={fill}
          style={{ animationDelay: delay, "--dx": dx } as CSSProperties}
        />
      ))}
    </svg>
  );
}

/** The plague doctor mask on an anointed seat: the face, then the hat drawn over it. Decorative. */
export function PlagueMask() {
  return (
    <svg className="tbl-plague" viewBox="0 0 100 100" aria-hidden="true">
      <g className="tbl-plague-mask">
        <path d="M50 25Q60 21 71 25Q73 30 71 33Q78 36 84 46Q69 39 58 37Q50 34 50 25Z" fill="#d8c39a" stroke="#3a2a18" strokeWidth={1} strokeLinejoin="round" />
        <path d="M62 35.5Q72 37 79 42.5" fill="none" stroke="#3a2a18" strokeWidth={0.7} strokeDasharray="1.5 1.2" />
        <g className="tbl-plague-eyes" fill="#b6f04a" stroke="#2b1d10" strokeWidth={1.2}>
          <circle cx={56} cy={30} r={2.9} />
          <circle cx={65.5} cy={30} r={2.9} />
        </g>
        <path d="M51.5 23.5Q51 11 60.5 11T69.5 23.5Z" fill="#17130f" stroke="#c29a3f" strokeWidth={0.7} />
        <path d="M51.6 20.5Q60.5 23 69.4 20.5L69.5 23.5H51.5Z" fill="#7a1f2b" />
        <ellipse cx={60.5} cy={24} rx={15.5} ry={3} fill="#17130f" stroke="#c29a3f" strokeWidth={0.7} />
      </g>
    </svg>
  );
}
