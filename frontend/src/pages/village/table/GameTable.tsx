import { useLayoutEffect, useRef, useState, type ReactNode, type RefObject } from "react";
import { Flame } from "lucide-react";
import type { RoleName } from "@/api/types";
import { cn } from "@/lib/utils";
import { plural, useI18n } from "@/i18n";
import { useRoles } from "@/lib/useRoles";
import { ArrowLayer } from "./Arrows";
import { seatPos } from "./geometry";
import type { PlagueTarget } from "../play/playState";
import { PlagueSpread } from "./PlagueMask";
import { rememberTable, tableId } from "./plagueMemory";
import { Seat } from "./Seat";
import "./table.css";

export type Arrow = { from: string | string[]; to: string; tone: "evil" | "good" | "ink" | "stealer" | "neutral"; faint?: boolean }; // faint: someone else's choice
export type SeatInfo = { username: string; dead: boolean; role: RoleName | null; anointed?: boolean; plagued?: boolean }; // plagued: dead of the plague

export type GameTableProps = {
  seats: SeatInfo[]; // already in seat order
  covered?: boolean; // every card face down (the viewer's own card is face down)
  phase: "NIGHT" | "DAY";
  title: string; // e.g. "Night 2", shown in the centre
  subtitle?: string; // e.g. the subphase or "4 alive"
  centre?: ReactNode; // e.g. a countdown
  corner?: ReactNode; // e.g. a button, top-right of the table's square box, outside the circle
  me?: string;
  actors?: string[]; // glow
  targets?: string[]; // tappable with a dashed outline; when given, the other seats are disabled
  tappable?: string[]; // when given, exactly these seats take a tap (with onTap), whatever glows
  selected?: string | null;
  counts?: Record<string, number>; // vote counts; a seat listed with 0 shows a 0 badge
  numbered?: string[]; // seats that show their position in this list (1, 2) in the vote badge
  focus?: string[]; // when given, the other seats are dimmed
  arrows?: Arrow[]; // from a username (or several: their centroid) to a username
  onTap?: (username: string) => void; // undefined = read only
  /** day plague reports: the anointed seats whose mask is a report button */
  plague?: { targets: Record<string, PlagueTarget>; sending: boolean; onReport: (username: string) => void };
};

/** Without `onTap`, none. Seats the server lists as actors or targets are tappable (dead voters included); with no `targets`, the living. */
export function isTappable(seat: SeatInfo, onTap: GameTableProps["onTap"], actors: string[], targets: string[] | undefined) {
  if (!onTap) return false;
  if (actors.includes(seat.username)) return true;
  return targets === undefined ? !seat.dead : targets.includes(seat.username);
}

/** The arrows in a fixed order (by source): the order of the votes may change, and an element that React moves in the DOM grows again. */
export const inFixedOrder = (arrows: Arrow[]) =>
  arrows.toSorted((a, b) => [a.from].flat().join(",").localeCompare([b.from].flat().join(",")));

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

// The stage colours that change with the phase/theme (registered in table.css).
const LOOK = ["color", "--tbl-bg-0", "--tbl-bg-1", "--tbl-bg-2", "--tbl-evil", "--tbl-good", "--tbl-stealer", "--tbl-neutral", "--tbl-ink", "--tbl-target", "--tbl-flame"];
// Night arrows take the faction colour of the actor's role (RoleResponse.type).
const TONE_OF: Record<string, Arrow["tone"]> = { GOOD: "good", EVIL: "evil", VICTORY_STEALER: "stealer", NEUTRAL: "neutral" };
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

const ARROW_GAP_PX = 8; // clear of the dashed ring around selected/own seats

/** Token radius plus a small gap, in viewBox units (percent of the stage): arrows stop this far from the seat centres. */
function useArrowPad(ref: RefObject<HTMLDivElement | null>) {
  const [pad, setPad] = useState(4);
  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    const measure = () => {
      const token = el.querySelector<HTMLElement>(".tbl-seat")?.offsetWidth ?? 44;
      if (el.clientWidth > 0) setPad(((token / 2 + ARROW_GAP_PX) * 100) / el.clientWidth);
    };
    measure();
    if (typeof ResizeObserver === "undefined") return;
    const ro = new ResizeObserver(measure);
    ro.observe(el);
    return () => ro.disconnect();
  }, [ref]);
  return pad;
}

/** Seat indexes of the nearest non-dead seat on each side of seat i (circular): where a plague death passes on. */
function neighboursAlive(seats: SeatInfo[], i: number): number[] {
  const n = seats.length;
  const found: number[] = [];
  for (const step of [-1, 1]) {
    for (let k = 1; k < n; k++) {
      const j = (i + k * step + n) % n;
      if (!seats[j].dead) {
        found.push(j);
        break;
      }
    }
  }
  return found;
}

/** The round table: seats on a circle, arrows across it, the centre in the middle. Read only unless `onTap` is given. */
export function GameTable(props: GameTableProps) {
  const { seats, covered = false, phase, title, subtitle, centre, corner, me, actors = [], targets, selected = null, counts = {}, numbered = [], focus, arrows = [], onTap, plague } = props;
  const { t } = useI18n();
  const placed = seats.map((seat, i) => ({ seat, point: seatPos(i, seats.length) }));
  const positions = new Map(placed.map(({ seat, point }) => [seat.username, point]));
  const alive = seats.filter((s) => !s.dead).length;
  const ref = useCarriedLook();
  const pad = useArrowPad(ref);
  const roles = useRoles();
  const roleOf = new Map(seats.map((s) => [s.username, s.role]));
  const table = tableId(seats);
  useLayoutEffect(() => rememberTable(seats)); // after each commit; the children read it when they mount, before this commit
  // each plague death passes on to the anointed neighbours: their masks pop in, and the puffs fly to them
  const plagueDeaths = placed.flatMap(({ seat, point }, i) => (seat.plagued ? [{ seat, from: point, next: neighboursAlive(seats, i).filter((j) => seats[j].anointed) }] : []));
  const caught = new Set(plagueDeaths.flatMap(({ next }) => next.map((j) => seats[j].username)));
  // the faction colour of a seat's role, when the viewer may see it (not while the cards are covered: it would show the role)
  const toneOf = (username: string): Arrow["tone"] | undefined => {
    const role = roleOf.get(username);
    const type = role ? roles?.get(role)?.type : undefined;
    return !covered && type ? TONE_OF[type] : undefined;
  };
  // night arrows take the actor's faction colour
  const tinted = arrows.map((a) => {
    if (a.tone === "ink") return a;
    const tone = toneOf([a.from].flat()[0]);
    return tone ? { ...a, tone } : a;
  });

  return (
    <div ref={ref} className={cn("tbl-stage", phase === "NIGHT" ? "tbl-night" : "tbl-day")} role="group" aria-label={plural(t, "game.table.label", alive)}>
      <div className="tbl-fire" aria-hidden="true" />
      <Centre title={title} subtitle={subtitle} centre={centre} />
      <ArrowLayer arrows={inFixedOrder(tinted)} positions={positions} pad={pad} />
      {plagueDeaths.map(({ seat, from, next }) => (
        <PlagueSpread key={seat.username} username={seat.username} table={table} from={from} to={next.map((j) => placed[j].point)} />
      ))}
      {placed.map(({ seat, point }) => (
        <Seat
          key={seat.username}
          username={seat.username}
          position={point}
          dead={seat.dead}
          plagued={!!seat.plagued}
          caught={caught.has(seat.username)}
          table={table}
          role={seat.role}
          anointed={!!seat.anointed}
          report={plague && plague.targets[seat.username] ? { target: plague.targets[seat.username], sending: plague.sending, onReport: () => plague.onReport(seat.username) } : undefined}
          covered={covered}
          votes={counts[seat.username]}
          order={numbered.indexOf(seat.username) + 1 || undefined}
          mine={seat.username === me}
          glow={actors.includes(seat.username)}
          target={targets?.includes(seat.username) ?? false}
          selected={selected === seat.username}
          tone={selected === seat.username ? toneOf(seat.username) : undefined}
          tappable={props.tappable ? !!onTap && props.tappable.includes(seat.username) : isTappable(seat, onTap, actors, targets)}
          interactive={!!onTap}
          faded={focus ? !focus.includes(seat.username) : false}
          onTap={() => onTap?.(seat.username)}
        />
      ))}
      {corner && <div className="absolute top-0 right-0 z-20">{corner}</div>}
    </div>
  );
}
