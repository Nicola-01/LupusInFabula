import { Flame, RotateCcw, RotateCw, X } from "lucide-react";
import { createPortal } from "react-dom";
import { useState } from "react";
import type { CSSProperties, KeyboardEvent as ReactKeyboardEvent, PointerEvent as ReactPointerEvent, ReactNode, RefObject } from "react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { useUserColor } from "@/components/lupus";
import { plural, useI18n } from "@/i18n";
import { arrowOffset } from "./helpers";
import type { Drag } from "./useSeatDrag";

const initial = (u: string) => u.charAt(0).toUpperCase();

const ARROW =
  "pointer-events-auto absolute -mt-4 -ml-4 size-8 rounded-full border-2 border-lf-brass bg-lf-brass text-[#1f160f] shadow-[0_2px_4px_rgba(0,0,0,.35)] transition-[filter] hover:bg-lf-brass hover:brightness-110 active:brightness-95";

/** Hooks cannot run inside the seat map: this child reads the user's colour and passes its style down. */
function SeatColor({ name, children }: { name: string; children: (style: CSSProperties) => ReactNode }) {
  const { bg, ink } = useUserColor(name);
  return <>{children({ backgroundColor: bg, color: ink })}</>;
}

export type SeatHandlers = {
  onPress: (e: ReactPointerEvent, name: string) => void;
  onTap: (name: string) => void;
  onKey: (e: ReactKeyboardEvent, name: string) => void;
  onNudge: (name: string, dir: -1 | 1) => void;
  onRemove: (name: string) => void;
};

type Props = {
  players: string[];
  /** Interactive: seats can be tapped, dragged and moved with the keyboard. */
  handlers?: SeatHandlers;
  selected?: string | null;
  drag?: Drag | null;
  tableRef?: RefObject<HTMLDivElement | null>;
};

/**
 * Round table: seat i sits at i * 360 / N degrees (seat 0 at the top, clockwise). Each seat is a slot
 * rotated to its angle; the token counter-rotates so it stays upright. Every slot covers the whole table,
 * so slots ignore the pointer and only the buttons inside take it (else the last slot would cover all seats).
 *
 * The <li>s are rendered in alphabetical order, not seat order: the seat position lives only in the transform.
 * Reordering seats must not move DOM nodes, because React re-inserting a node drops its CSS transition and the
 * seat would jump instead of turning. The seat index is looked up in `players`.
 */
export function SeatRing({ players, handlers, selected = null, drag = null, tableRef }: Props) {
  const { t } = useI18n();
  const N = players.length;
  const step = N ? 360 / N : 0;
  const label = (u: string) => (N > 8 ? u.slice(0, 6) : u);
  const order = [...players].sort((a, b) => a.localeCompare(b)); // stable DOM order, see the JSDoc
  const ghost = useUserColor(drag?.name ?? "");
  // Unwrapped angle per name: a seat always turns the short way (332 -> 0 is +28, not -332).
  const [angles, setAngles] = useState<Record<string, number>>({});
  const nextAngles: Record<string, number> = {};
  players.forEach((u, i) => {
    const target = i * step;
    const prev = angles[u];
    nextAngles[u] = prev === undefined ? target : prev + ((((target - prev) % 360) + 540) % 360) - 180;
  });
  const changed = Object.keys(nextAngles).length !== Object.keys(angles).length || players.some((u) => nextAngles[u] !== angles[u]);
  if (changed) setAngles(nextAngles); // state set during render: React re-renders at once, the second pass matches and stops

  return (
    <div ref={tableRef} className="relative mx-auto aspect-square w-[min(100%,360px)]">
      <div
        aria-hidden="true"
        className="absolute inset-[24%] flex flex-col items-center justify-center gap-0.5 rounded-full border-[3px] border-double border-lf-brass bg-[radial-gradient(circle_at_50%_45%,var(--lf-felt)_0_55%,rgba(0,0,0,.25)_100%)] px-2 text-center text-lf-on-felt shadow-[inset_0_0_24px_rgba(0,0,0,.35),0_4px_10px_rgba(60,40,20,.25)]"
      >
        <Flame className="size-7 text-[#f0b25a]" />
        <span className="font-lf-heading text-sm font-bold">{N ? t("newGame.seats.count", { n: N }) : t("newGame.seats.empty")}</span>
      </div>

      <ol aria-label={t("newGame.seats.ring", { count: plural(t, "newGame.player", N) })} className="absolute inset-0 m-0 list-none p-0">
        {drag && (
          <li className="pointer-events-none absolute inset-0 motion-safe:transition-transform motion-safe:duration-[260ms]" style={{ transform: `rotate(${drag.target * step}deg)` }} aria-hidden="true">
            <div className="absolute top-[9%] left-1/2 size-0" style={{ transform: `rotate(${-drag.target * step}deg)` }}>
              <span className="absolute top-0 left-0 size-11 -translate-1/2 rounded-full border-2 border-dashed border-lf-brass bg-lf-hl" />
            </div>
          </li>
        )}
        {order.map((u) => {
          const i = players.indexOf(u);
          const deg = nextAngles[u];
          const isSel = selected === u;
          const seatNo = (
            <span aria-hidden="true" className="absolute -top-2 -left-2 grid size-5 place-items-center rounded-full border-[1.5px] border-lf-brass bg-lf-paper text-[11px] leading-none font-bold text-lf-ink">
              {i + 1}
            </span>
          );
          const seatClass = cn(
            "lf-token pointer-events-auto absolute top-0 left-0 size-11 -translate-1/2 touch-none p-0 text-[15px] select-none",
            i === 0 && "outline-[3px] outline-offset-[3px] outline-lf-brass",
            drag?.name === u && "pointer-events-none opacity-35",
          );
          return (
            <li key={u} className={cn("pointer-events-none absolute inset-0 motion-safe:transition-transform motion-safe:duration-[260ms]", isSel && "z-10")} style={{ transform: `rotate(${deg}deg)` }}>
              <div className="absolute top-[9%] left-1/2 size-0" style={{ transform: `rotate(${-deg}deg)` }}>
                <SeatColor name={u}>
                  {(style) =>
                    handlers ? (
                      <button
                        type="button"
                        className={cn(seatClass, "cursor-grab hover:brightness-110 aria-pressed:shadow-[0_0_0_3px_var(--lf-paper),0_0_0_6px_var(--lf-rubric),0_2px_4px_rgba(0,0,0,.3)]")}
                        style={style}
                        aria-pressed={isSel}
                        aria-label={t("newGame.seats.token", { name: u, n: i + 1, total: N })}
                        title={u}
                        onPointerDown={(e) => handlers.onPress(e, u)}
                        onClick={() => handlers.onTap(u)}
                        onKeyDown={(e) => handlers.onKey(e, u)}
                      >
                        {initial(u)}
                        {seatNo}
                      </button>
                    ) : (
                      <span role="img" aria-label={t("newGame.seats.readOnly", { n: i + 1, name: u })} className={seatClass} style={style}>
                        {initial(u)}
                        {seatNo}
                      </span>
                    )
                  }
                </SeatColor>
                {handlers && isSel && (
                  <>
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      aria-label={t("newGame.seats.moveTo", { name: u, n: ((i - 1 + N) % N) + 1 })}
                      className={ARROW}
                      style={arrowOffset(deg, -1)}
                      onClick={() => handlers.onNudge(u, -1)}
                    >
                      <RotateCcw className="size-4" strokeWidth={2.5} />
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      aria-label={t("newGame.seats.moveTo", { name: u, n: ((i + 1) % N) + 1 })}
                      className={ARROW}
                      style={arrowOffset(deg, 1)}
                      onClick={() => handlers.onNudge(u, 1)}
                    >
                      <RotateCw className="size-4" strokeWidth={2.5} />
                    </Button>
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      aria-label={t("newGame.players.remove", { name: u })}
                      title={t("newGame.players.remove", { name: u })}
                      onClick={() => handlers.onRemove(u)}
                      className="pointer-events-auto absolute z-20 top-[-2.125rem] left-5 -ml-3.5 size-7 rounded-full border-2 border-lf-paper bg-lf-rubric text-white shadow-[0_2px_4px_rgba(0,0,0,.35)] hover:bg-lf-rubric hover:brightness-110"
                    >
                      <X className="size-4" strokeWidth={3} />
                    </Button>
                  </>
                )}
                <span aria-hidden="true" className="absolute top-[1.6rem] left-1/2 -translate-x-1/2 text-xs font-bold whitespace-nowrap text-lf-ink [text-shadow:0_0_3px_var(--lf-paper)]">
                  {label(u)}
                </span>
              </div>
            </li>
          );
        })}
      </ol>

      {/* portal: a transformed ancestor (the step's slide-in) would make `fixed` relative to it and clip it */}
      {drag &&
        createPortal(
          <span
            aria-hidden="true"
            className="lf-token pointer-events-none fixed z-60 size-11 -translate-1/2 text-[15px] shadow-lg"
            style={{ left: drag.x, top: drag.y, backgroundColor: ghost.bg, color: ghost.ink }}
          >
            {initial(drag.name)}
          </span>,
          document.body,
        )}
    </div>
  );
}
