import { bentArrow, quadAt, type Point } from "./geometry";
import type { Arrow } from "./GameTable";

export type Footprint = { from: Point; to: Point; tone: Arrow["tone"]; invite?: boolean }; // invite: a disc (the beer) in the middle

/** Footprints of a move, alternating left and right, in the colour of the mover. Drawn under the tokens. */
export function Footprints({ paths, pad }: { paths: Footprint[]; pad: number }) {
  if (paths.length === 0) return null;
  return (
    <>
      <svg className="tbl-svg" viewBox="0 0 100 100" aria-hidden="true">
        {paths.map((f, i) => {
          const q = bentArrow(f.from, f.to, pad, pad);
          return (
            <g key={i} style={{ color: `var(--tbl-${f.tone})` }}>
              {Array.from({ length: 8 }, (_, k) => {
                const step = k + 1;
                const { p, d } = quadAt(q, step / 9);
                const l = Math.hypot(d.x, d.y) || 1, ux = d.x / l, uy = d.y / l;
                const side = step % 2 ? 1 : -1;
                const angle = (Math.atan2(uy, ux) * 180) / Math.PI;
                return (
                  <ellipse
                    key={step}
                    transform={`translate(${p.x - uy * 1.1 * side} ${p.y + ux * 1.1 * side}) rotate(${angle - 90})`}
                    rx={0.45}
                    ry={0.8}
                    fill="currentColor"
                    opacity={0.55}
                  />
                );
              })}
            </g>
          );
        })}
      </svg>
      {paths.map((f, i) => {
        if (!f.invite) return null;
        const mid = quadAt(bentArrow(f.from, f.to, pad, pad), 0.5).p;
        return (
          <span key={i} className="tbl-arrow-disc" style={{ left: `${mid.x}%`, top: `${mid.y}%`, background: "var(--lf-paper)", color: "var(--lf-ink)" }} aria-hidden="true">
            <i className="fas fa-beer" />
          </span>
        );
      })}
    </>
  );
}
