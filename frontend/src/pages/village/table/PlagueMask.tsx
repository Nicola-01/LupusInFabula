import { useState, type CSSProperties, type ReactNode } from "react";
import { cn } from "@/lib/utils";
import type { Point } from "./geometry";
import { wasAlive, wasClean } from "./plagueMemory";

/** The plague smoke behind an anointed seat: four puffs, each with its own start delay and drift (--dx). Decorative. */
const PUFFS: [number, number, number, string, string, string][] = [
  [34, 44, 8, "#7fa83a", "0s", "-4px"],
  [47, 51, 10, "#5d8030", "-0.9s", "6px"],
  [60, 46, 12, "#a3bd55", "-1.8s", "-8px"],
  [39, 53, 8, "#7fa83a", "-2.7s", "10px"],
];

const PUFFS_PER_TARGET = 6; // the puffs of one death, flying to each anointed neighbour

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

/** The plague doctor's face: the mask, the eyes (children, drawn before the hat), then the hat over it. */
function Face({ children }: { children: ReactNode }) {
  return (
    <>
      <path d="M50 25Q60 21 71 25Q73 30 71 33Q78 36 84 46Q69 39 58 37Q50 34 50 25Z" fill="#d8c39a" stroke="#3a2a18" strokeWidth={1} strokeLinejoin="round" />
      <path d="M62 35.5Q72 37 79 42.5" fill="none" stroke="#3a2a18" strokeWidth={0.7} strokeDasharray="1.5 1.2" />
      {children}
      <path d="M51.5 23.5Q51 11 60.5 11T69.5 23.5Z" fill="#17130f" stroke="#c29a3f" strokeWidth={0.7} />
      <path d="M51.6 20.5Q60.5 23 69.4 20.5L69.5 23.5H51.5Z" fill="#7a1f2b" />
      <ellipse cx={60.5} cy={24} rx={15.5} ry={3} fill="#17130f" stroke="#c29a3f" strokeWidth={0.7} />
    </>
  );
}

/**
 * The plague doctor mask on an anointed seat: the face, then the hat drawn over it. Decorative.
 * `caught`: the seat is the neighbour of a plague death; its mask pops in once, if it was clean on the table last shown.
 */
export function PlagueMask({ username, table, caught = false }: { username: string; table: string; caught?: boolean }) {
  // the pop-in is a latch: the class goes once its animation ends, so a later mount (page load) shows the mask at once
  const [popIn, setPopIn] = useState(() => caught && wasClean(username, table));
  return (
    <svg
      className={cn("tbl-plague", caught && popIn && "tbl-plague-caught")}
      viewBox="0 0 100 100"
      aria-hidden="true"
      onAnimationEnd={(e) => {
        if (e.animationName === "tbl-plague-caught") setPopIn(false);
      }}
    >
      <g className="tbl-plague-mask">
        <Face>
          <g className="tbl-plague-eyes" fill="#b6f04a" stroke="#2b1d10" strokeWidth={1.2}>
            <circle cx={56} cy={30} r={2.9} />
            <circle cx={65.5} cy={30} r={2.9} />
          </g>
        </Face>
      </g>
    </svg>
  );
}

/**
 * A dead seat of the plague: the living mask, mirrored, lies beside the skull, the eyes go out. Animated only when the death happens on the
 * table on screen (`dying`); otherwise the final state is shown at once.
 */
export function PlagueDeath({ username, table }: { username: string; table: string }) {
  const [dying, setDying] = useState(() => wasAlive(username, table));
  return (
    <svg
      className={cn("tbl-plague", "tbl-plague-dead", dying && "tbl-plague-dying")}
      viewBox="0 0 100 100"
      aria-hidden="true"
      onAnimationEnd={(e) => {
        if (e.animationName === "tbl-plague-gray") setDying(false);
      }}
    >
      <g className="tbl-plague-dead-mask">
        {/* the living mask mirrored across the token's vertical axis, so the role card does not cover it */}
        <g transform="translate(100 5) scale(-1 1)">
          <Face>
            <g fill="#1c1710" stroke="#2b1d10" strokeWidth={1.2}>
              <circle cx={56} cy={30} r={2.9} />
              <circle cx={65.5} cy={30} r={2.9} />
            </g>
            <g className="tbl-plague-lit" fill="#b6f04a" stroke="#2b1d10" strokeWidth={1.2}>
              <circle cx={56} cy={30} r={2.9} />
              <circle cx={65.5} cy={30} r={2.9} />
            </g>
            <path
              className="tbl-plague-shut"
              d="M54.3 28.3l3.4 3.4m0-3.4l-3.4 3.4M63.8 28.3l3.4 3.4m0-3.4l-3.4 3.4"
              fill="none"
              stroke="#d8c39a"
              strokeWidth={1.1}
              strokeLinecap="round"
            />
          </Face>
        </g>
      </g>
    </svg>
  );
}

/**
 * The green puffs of a plague death, flying from the dying seat (`from`) to its anointed neighbours (`to`), in percent of the
 * stage (the viewBox units). Animated once, when the death happens on the table on screen; renders nothing afterwards.
 */
export function PlagueSpread({ username, table, from, to }: { username: string; table: string; from: Point; to: Point[] }) {
  const [dying, setDying] = useState(() => wasAlive(username, table));
  if (!dying || to.length === 0) return null;
  return (
    <svg className="tbl-plague-spread" viewBox="0 0 100 100" aria-hidden="true">
      {to.map((target, k) =>
        Array.from({ length: PUFFS_PER_TARGET }, (_, i) => (
          <circle
            key={`${k}-${i}`}
            className="tbl-plague-puff"
            cx={from.x}
            cy={from.y}
            r={1 + (i % 3) * 0.3}
            fill={i % 2 ? "#a3cf45" : "#7fae2c"}
            style={{ "--x": `${target.x - from.x}px`, "--y": `${target.y - from.y}px`, "--d": `${(1.4 + i * 0.1).toFixed(1)}s` } as CSSProperties}
            // the last puff to land ends the animation
            onAnimationEnd={k === to.length - 1 && i === PUFFS_PER_TARGET - 1 ? () => setDying(false) : undefined}
          />
        )),
      )}
    </svg>
  );
}
