import type { SeatMark } from "./nightScene";
import { BOX } from "./marksLayout";

const at = (b: { x: number; y: number }) => ({ left: b.x, top: b.y });

// Feather of the vulture's points (the same shape as the mockup); filled when scored.
function Feather({ filled }: { filled: boolean }) {
  return (
    <svg viewBox="0 0 24 24" width={12} height={12} className={filled ? "tbl-pts-on" : "tbl-pts-off"} aria-hidden="true">
      <path d="M3 21C7 14 12 8 21 3C19 11 14 17 7 21Z" fill={filled ? "currentColor" : "none"} stroke="currentColor" strokeWidth={1.6} strokeLinejoin="round" />
      <path d="M3 21L14 10" stroke="currentColor" strokeWidth={1.4} fill="none" />
    </svg>
  );
}

/**
 * The marks the roles left on a seat, drawn around the 44px token (positions: see table.css). Decorative: the seat's
 * label says the same. Placed to stay clear of the vote badge (top-left), the role card (bottom-right) and the name.
 */
export function SeatMarks({ mark, disguised, watched }: { mark?: SeatMark; disguised: boolean; watched?: "watch" | "track" }) {
  return (
    <>
      {mark?.charmed && (
        <>
          <svg className="tbl-charm-ring" viewBox="0 0 52 52" aria-hidden="true">
            <circle className="tbl-spin" cx={26} cy={26} r={24} strokeDasharray="40 10.27 40 10.27 40 10.27" />
          </svg>
          <i className="tbl-charm-note fas fa-music" style={at(BOX.charm)} aria-hidden="true" />
        </>
      )}
      {mark?.hunted && (
        <>
          <span className="tbl-hunt-ring" aria-hidden="true" />
          <span className="tbl-disc tbl-disc-hunt" style={at(BOX.gavel)} aria-hidden="true">
            <i className="fas fa-gavel" />
          </span>
        </>
      )}
      {mark?.bet && (
        <span className="tbl-disc tbl-disc-coin" style={at(BOX.coin)} aria-hidden="true">
          <i className="fas fa-dice" />
        </span>
      )}
      {mark?.points && (
        <span className="tbl-pts" style={at(BOX.points)} aria-hidden="true">
          {Array.from({ length: mark.points.needed }, (_, k) => (
            <Feather key={k} filled={k < mark.points!.done} />
          ))}
        </span>
      )}
      {disguised && (
        <svg className="tbl-mask" viewBox="0 0 24 24" style={{ ...at(BOX.mask), width: BOX.mask.w, height: BOX.mask.h }} aria-hidden="true">
          <path d="M1.5 6Q12 0 22.5 6Q23 15 12 23Q1 15 1.5 6Z" fill="#f4e9d1" stroke="#2b1d12" strokeWidth={1.6} />
          <path d="M5 9.5Q8 12.5 10.5 9.5M13.5 9.5Q16 12.5 19 9.5" fill="none" stroke="#2b1d12" strokeWidth={1.8} strokeLinecap="round" />
        </svg>
      )}
      {watched && (
        <span className="tbl-disc tbl-disc-watch" style={at(BOX.watched)} aria-hidden="true">
          <i className={`fas ${watched === "track" ? "fa-shoe-prints" : "fa-eye"}`} />
        </span>
      )}
    </>
  );
}
