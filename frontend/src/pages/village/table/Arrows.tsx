import { Fragment, useId, type CSSProperties } from "react";
import { cn } from "@/lib/utils";
import type { Arrow } from "./GameTable";
import { bentArrow, centroid, pathData, type Point, quadAt, quadCubics, selfLoop, shrink } from "./geometry";

const TONES: Arrow["tone"][] = ["evil", "good", "ink", "stealer", "neutral", "brass", "charm"];
// Background of the disc at the middle of an arrow (`icon`), per tone.
const DISC: Record<Arrow["tone"], string> = {
  evil: "var(--tbl-evil)",
  good: "var(--tbl-good)",
  ink: "var(--tbl-ink)",
  stealer: "var(--tbl-stealer)",
  neutral: "var(--tbl-neutral)",
  brass: "var(--lf-brass)",
  charm: "var(--tbl-charm)",
};
// How far the marker tip goes past the path end: (10 - refX) * markerWidth / 10 * stroke-width (0.55, table.css).
const HEAD_TIP = (2 * 4 * 0.55) / 10;

/**
 * SVG path for one arrow (`d`), the stub it grows from (`d0`: the same curve at 5% of its size) and the point where
 * its icon sits (`mid`), or null when a username is not on the table. Every arrow bends, so a -> b and b -> a never
 * overlap; a seat pointing at itself gets a round loop (selfLoop). Ends are token positions (`tokens`), or the seat
 * places (`places`) for `place` arrows; a `both` place arrow also starts from its place.
 */
function arrowPath(arrow: Arrow, tokens: Map<string, Point>, places: Map<string, Point>, pad: number) {
  const names = Array.isArray(arrow.from) ? arrow.from : [arrow.from];
  const starts = arrow.both && arrow.place ? places : tokens;
  const froms = names.map((n) => starts.get(n)).filter((p): p is Point => !!p);
  const to = (arrow.place ? places : tokens).get(arrow.to);
  if (froms.length === 0 || !to) return null;
  // The tip sits HEAD_TIP past the path end (and start, with `both`). A centroid of several seats is not a token: start right there.
  const tip = pad + HEAD_TIP;
  if (names.length === 1 && names[0] === arrow.to) {
    const points = selfLoop(to, tip);
    return { d: pathData(points), d0: pathData(shrink(points, 0.05)), mid: points[3] };
  }
  const q = bentArrow(centroid(froms), to, froms.length === 1 ? (arrow.both ? tip : pad) : 0, tip);
  const points = quadCubics(q);
  return { d: pathData(points), d0: pathData(shrink(points, 0.05)), mid: quadAt(q, 0.5).p };
}

/** Arrowhead marker for one tone; its fill comes from the tbl-head-<tone> class. `start`: the head at the path start. */
function Head({ id, tone, start }: { id: string; tone: Arrow["tone"]; start?: boolean }) {
  return (
    <marker id={id} viewBox="0 0 10 10" refX="8" refY="5" markerWidth="4" markerHeight="4" orient={start ? "auto-start-reverse" : "auto"}>
      <path d="M0,0 L10,5 L0,10 z" className={`tbl-head-${tone}`} />
    </marker>
  );
}

/** Arrows drawn over the stage (viewBox 0..100, same units as the seats). */
/** `tokens`: where each token is now; `places`: the seat places; `pad`: distance kept from the centres (token radius plus a gap), in viewBox units. */
export function ArrowLayer({ arrows, tokens, places, pad }: { arrows: Arrow[]; tokens: Map<string, Point>; places: Map<string, Point>; pad: number }) {
  // Marker ids must be unique in the document; useId contains ":", which url(#...) does not accept.
  const id = `tbl-${useId().replace(/:/g, "")}`;
  // Keyed by source (plus a counter for repeats), so a re-pointed arrow is the same element and its end moves.
  const seen = new Map<string, number>();
  const drawn = arrows.flatMap((a) => {
    const path = arrowPath(a, tokens, places, pad);
    if (!path) return [];
    const source = [a.from].flat().join(",");
    const n = seen.get(source) ?? 0;
    seen.set(source, n + 1);
    const end = (a.place ? places : tokens).get(a.to)!;
    return [{ key: `${source}#${n}`, arrow: a, end, ...path }];
  });
  if (drawn.length === 0) return null;
  return (
    <>
      <svg viewBox="0 0 100 100" className="pointer-events-none absolute inset-0 size-full overflow-visible" aria-hidden="true">
        <defs>
          {TONES.map((tone) => <Head key={tone} id={`${id}-${tone}`} tone={tone} />)}
          {TONES.map((tone) => <Head key={`s-${tone}`} id={`${id}-s-${tone}`} tone={tone} start />)}
        </defs>
        {drawn.map(({ key, arrow: a, end, d, d0 }) => (
          <Fragment key={key}>
            <path
              d={d}
              style={{ "--tbl-d": `path("${d}")`, "--tbl-d0": `path("${d0}")` } as CSSProperties}
              className={cn("tbl-arrow", `tbl-arrow-${a.tone}`, a.faint && "tbl-arrow-faint", a.miss && "tbl-arrow-miss")}
              markerEnd={`url(#${id}-${a.tone})`}
              markerStart={a.both ? `url(#${id}-s-${a.tone})` : undefined}
            />
            {/* nobody there: an X on the empty place */}
            {a.miss && (
              <path d={`M${end.x - 1.3} ${end.y - 1.3}l2.6 2.6M${end.x + 1.3} ${end.y - 1.3}l-2.6 2.6`} className={cn("tbl-x", `tbl-arrow-${a.tone}`)} />
            )}
          </Fragment>
        ))}
      </svg>
      {drawn.map(({ key, arrow: a, mid }) =>
        a.icon ? (
          <span key={`icon-${key}`} className="tbl-arrow-disc" style={{ left: `${mid.x}%`, top: `${mid.y}%`, background: DISC[a.tone] }} aria-hidden="true">
            <i className={`fas ${a.icon}`} />
          </span>
        ) : null,
      )}
    </>
  );
}
