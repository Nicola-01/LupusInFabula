import { useId, type CSSProperties } from "react";
import { cn } from "@/lib/utils";
import type { Arrow } from "./GameTable";
import { bentArrow, centroid, pathData, type Point, quadCubics, selfLoop, shrink } from "./geometry";

const TONES: Arrow["tone"][] = ["evil", "good", "ink", "stealer", "neutral"];
// How far the marker tip goes past the path end: (10 - refX) * markerWidth / 10 * stroke-width (0.55, table.css).
const HEAD_TIP = (2 * 4 * 0.55) / 10;

/**
 * SVG path for one arrow (`d`) and the stub it grows from (`d0`: the same curve at 5% of its size),
 * or null when a username is not on the table. Every arrow bends, so a -> b and b -> a never overlap; a seat pointing at itself gets a round loop (selfLoop).
 */
function arrowPath(arrow: Arrow, positions: Map<string, Point>, pad: number): { d: string; d0: string } | null {
  const names = Array.isArray(arrow.from) ? arrow.from : [arrow.from];
  const froms = names.map((n) => positions.get(n)).filter((p): p is Point => !!p);
  const to = positions.get(arrow.to);
  if (froms.length === 0 || !to) return null;
  // The tip sits HEAD_TIP past the path end. A centroid of several seats is not a token: start right there.
  const points = names.length === 1 && names[0] === arrow.to
    ? selfLoop(to, pad + HEAD_TIP)
    : quadCubics(bentArrow(centroid(froms), to, froms.length === 1 ? pad : 0, pad + HEAD_TIP));
  return { d: pathData(points), d0: pathData(shrink(points, 0.05)) };
}

/** Arrowhead marker for one tone; its fill comes from the tbl-head-<tone> class. */
function Head({ id, tone }: { id: string; tone: Arrow["tone"] }) {
  return (
    <marker id={id} viewBox="0 0 10 10" refX="8" refY="5" markerWidth="4" markerHeight="4" orient="auto">
      <path d="M0,0 L10,5 L0,10 z" className={`tbl-head-${tone}`} />
    </marker>
  );
}

/** Arrows drawn over the stage (viewBox 0..100, same units as the seats). */
/** `pad`: distance kept from the seat centres (token radius plus a gap), in viewBox units. */
export function ArrowLayer({ arrows, positions, pad }: { arrows: Arrow[]; positions: Map<string, Point>; pad: number }) {
  // Marker ids must be unique in the document; useId contains ":", which url(#...) does not accept.
  const id = `tbl-${useId().replace(/:/g, "")}`;
  // Keyed by source (plus a counter for repeats), so a re-pointed arrow is the same element and its end moves.
  const seen = new Map<string, number>();
  const drawn = arrows.flatMap((a) => {
    const path = arrowPath(a, positions, pad);
    if (!path) return [];
    const source = [a.from].flat().join(",");
    const n = seen.get(source) ?? 0;
    seen.set(source, n + 1);
    return [{ key: `${source}#${n}`, tone: a.tone, faint: a.faint, ...path }];
  });
  if (drawn.length === 0) return null;
  return (
    <svg viewBox="0 0 100 100" className="pointer-events-none absolute inset-0 size-full overflow-visible" aria-hidden="true">
      <defs>
        {TONES.map((tone) => <Head key={tone} id={`${id}-${tone}`} tone={tone} />)}
      </defs>
      {drawn.map(({ key, tone, faint, d, d0 }) => (
        <path
          key={key}
          d={d}
          style={{ "--tbl-d": `path("${d}")`, "--tbl-d0": `path("${d0}")` } as CSSProperties}
          className={cn("tbl-arrow", `tbl-arrow-${tone}`, faint && "tbl-arrow-faint")}
          markerEnd={`url(#${id}-${tone})`}
        />
      ))}
    </svg>
  );
}
