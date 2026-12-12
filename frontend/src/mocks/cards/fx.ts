import type { CSSProperties } from "react";

// Shared colour and depth helpers for the A2 / A3 card mocks.

/** Metallic brass for the outer frame, the medallion rings and the ornaments. */
export const BRASS = "linear-gradient(135deg, #f1d488 0%, #c9a24a 30%, #8a6a22 60%, #d9b55e 100%)";

/** Faction colour mixed into the paper (0 = paper, 100 = full colour). */
export const tint = (color: string, pct: number) => `color-mix(in srgb, ${color} ${pct}%, var(--lf-paper))`;

/** Paper: edge vignette over the existing stripe. */
export const PAPER: CSSProperties = {
  backgroundImage:
    "radial-gradient(ellipse at center, transparent 55%, rgba(60,40,10,.18) 100%), repeating-linear-gradient(45deg, var(--lf-page-stripe) 0 1px, transparent 1px 8px)",
};

/** Round "gem" surface for the faction medallion (put the ring BRASS around it). */
export const gemStyle = (color: string): CSSProperties => ({
  background: `radial-gradient(circle at 35% 30%, color-mix(in srgb, ${color} 55%, white) 0%, ${color} 55%, color-mix(in srgb, ${color} 70%, black) 100%)`,
  boxShadow: "inset 0 -4px 8px rgba(0,0,0,.35), inset 0 3px 6px rgba(255,255,255,.25), 0 3px 6px rgba(0,0,0,.35)",
});

/** Logo files in public/media (wolf head in red, blackletter text). */
export const WOLF = "/media/logo_wolf_sm.svg";
export const LOGO_TEXT = "/media/logo_text_sm.svg";

/** Use an SVG as a mask so a CSS background (e.g. BRASS) shows through its shape. */
export const maskStyle = (url: string): CSSProperties => {
  const mask = `url(${url}) center/contain no-repeat`;
  return { WebkitMask: mask, mask };
};
