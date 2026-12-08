import { useLayoutEffect, useRef, type CSSProperties, type ReactNode } from "react";
import { Flame } from "lucide-react";
import type { RoleName } from "@/api/types";
import { cn } from "@/lib/utils";
import { plural, useI18n } from "@/i18n";
import { ArrowLayer } from "./Arrows";
import { FlipCard } from "./FlipCard";
import { outwardFrom, seatPos, type Point } from "./geometry";
import { Seat } from "./Seat";
import "./table.css";

export type Arrow = { from: string | string[]; to: string; tone: "evil" | "good" | "ink" };
export type SeatInfo = { username: string; dead: boolean; role: RoleName | null };

export type GameTableProps = {
  seats: SeatInfo[]; // already in seat order
  phase: "NIGHT" | "DAY";
  title: string; // e.g. "Night 2", shown in the centre
  subtitle?: string; // e.g. the subphase or "4 alive"
  centre?: ReactNode; // e.g. a countdown
  me?: string;
  actors?: string[]; // glow
  targets?: string[]; // tappable with a dashed outline; when given, the other seats are disabled
  selected?: string | null;
  counts?: Record<string, number>; // vote counts
  arrows?: Arrow[]; // from a username (or several: their centroid) to a username
  revealed?: boolean; // show the role cards face up next to the seats (game over)
  onTap?: (username: string) => void; // undefined = read only
};

type PlacedSeat = { seat: SeatInfo; point: Point };

const place = (p: Point): CSSProperties => ({ left: `${p.x}%`, top: `${p.y}%`, transform: "translate(-50%, -50%)" });

/** Without `onTap`, none. Seats the server lists as actors or targets are tappable (dead voters included); with no `targets`, the living. */
export function isTappable(seat: SeatInfo, onTap: GameTableProps["onTap"], actors: string[], targets: string[] | undefined) {
  if (!onTap) return false;
  if (actors.includes(seat.username)) return true;
  return targets === undefined ? !seat.dead : targets.includes(seat.username);
}

/** Centre of the round: flame, title, subtitle and the optional node (e.g. a countdown). */
function Centre({ title, subtitle, centre }: Pick<GameTableProps, "title" | "subtitle" | "centre">) {
  return (
    <div className="tbl-centre">
      <Flame className="tbl-centre-flame" aria-hidden="true" />
      <span className="tbl-centre-title">{title}</span>
      {subtitle && <span className="text-[11px] font-bold">{subtitle}</span>}
      {centre}
    </div>
  );
}

/** Role cards face up, just outside each seat that has a role. */
function RevealedCards({ placed }: { placed: PlacedSeat[] }) {
  return placed.map(({ seat, point }, i) =>
    seat.role ? (
      <div key={seat.username} className="absolute" style={place(outwardFrom(point, 15))}>
        <FlipCard role={seat.role} up delay={i * 80} className="h-12 w-8" />
      </div>
    ) : null,
  );
}

// The stage colours that change with the phase/theme (registered in table.css).
const LOOK = ["color", "--tbl-bg-0", "--tbl-bg-1", "--tbl-bg-2", "--tbl-evil", "--tbl-good", "--tbl-ink", "--tbl-target", "--tbl-flame"];
// Look of a table that just left the screen; kept until the end of the React commit only.
let leaving: Keyframe | null = null;

/**
 * A phase change often swaps the table for a new one (play form remounted per subphase, storyline step <-> now), and a
 * new element has nothing to transition from: so the table that mounts in the same commit fades from the old one's look.
 */
function useCarriedLook() {
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    if (leaving && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      // a single keyframe at offset 0: the end is the live value, so a theme flip during the fade is followed
      el.animate([{ ...leaving, offset: 0 }], { duration: 800, easing: "ease-in-out" });
    }
    return () => {
      const css = getComputedStyle(el);
      leaving = Object.fromEntries(LOOK.map((p) => [p, css.getPropertyValue(p)]));
      queueMicrotask(() => {
        leaving = null;
      });
    };
  }, []);
  return ref;
}

/** The round table: seats on a circle, arrows across it, the centre in the middle. Read only unless `onTap` is given. */
export function GameTable(props: GameTableProps) {
  const { seats, phase, title, subtitle, centre, me, actors = [], targets, selected = null, counts = {}, arrows = [], revealed = false, onTap } = props;
  const { t } = useI18n();
  const placed = seats.map((seat, i) => ({ seat, point: seatPos(i, seats.length) }));
  const positions = new Map(placed.map(({ seat, point }) => [seat.username, point]));
  const alive = seats.filter((s) => !s.dead).length;
  const ref = useCarriedLook();

  return (
    <div ref={ref} className={cn("tbl-stage", phase === "NIGHT" ? "tbl-night" : "tbl-day")} role="group" aria-label={plural(t, "game.table.label", alive)}>
      <div className="tbl-fire" aria-hidden="true" />
      <Centre title={title} subtitle={subtitle} centre={centre} />
      <ArrowLayer arrows={arrows} positions={positions} />
      {placed.map(({ seat, point }) => (
        <Seat
          key={seat.username}
          username={seat.username}
          position={point}
          dead={seat.dead}
          role={revealed ? null : seat.role}
          votes={counts[seat.username] ?? 0}
          mine={seat.username === me}
          glow={actors.includes(seat.username)}
          target={targets?.includes(seat.username) ?? false}
          selected={selected === seat.username}
          tappable={isTappable(seat, onTap, actors, targets)}
          onTap={() => onTap?.(seat.username)}
        />
      ))}
      {revealed && <RevealedCards placed={placed} />}
    </div>
  );
}
