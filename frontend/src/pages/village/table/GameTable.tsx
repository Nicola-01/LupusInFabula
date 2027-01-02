import { useLayoutEffect, useRef, useState, type ReactNode, type RefObject } from "react";
import { Flame } from "lucide-react";
import type { RoleName } from "@/api/types";
import { cn } from "@/lib/utils";
import { plural, useI18n } from "@/i18n";
import { useRoles } from "@/lib/useRoles";
import { ArrowLayer } from "./Arrows";
import { besideHost, type Point, seatPos } from "./geometry";
import { Footprints, type Footprint } from "./Footprints";
import { ScenePlaces } from "./ScenePlaces";
import { type NightScene, type SeatMark } from "./nightScene";
import type { PlagueTarget } from "../play/playState";
import { PlagueSpread } from "./PlagueMask";
import { rememberTable, tableId } from "./plagueMemory";
import { Seat } from "./Seat";
import "./table.css";

export type Arrow = {
  from: string | string[];
  to: string;
  tone: "evil" | "good" | "ink" | "stealer" | "neutral" | "brass" | "charm"; // brass: a swap; charm: the piper's charm (not retinted)
  faint?: boolean; // someone else's choice
  both?: boolean; // a head at the start too (a swap)
  place?: boolean; // ends at the seat place of `to`, not at its token (the token is elsewhere: redirected, or nobody there)
  miss?: boolean; // an X on the end place: nobody there
  icon?: string; // FA icon in a disc at the middle of the curve, e.g. "fa-feather-alt"
};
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
  /** the night's moves, footprints and marks from the log (nightScene.ts); not drawn while `covered` */
  scene?: NightScene;
  /** the marks left by the roles, by username (seatMarks.ts); not drawn while `covered` */
  marks?: Record<string, SeatMark>;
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
const LOOK = ["color", "--tbl-bg-0", "--tbl-bg-1", "--tbl-bg-2", "--tbl-evil", "--tbl-good", "--tbl-stealer", "--tbl-neutral", "--tbl-ink", "--tbl-target", "--tbl-flame", "--tbl-charm"];
// Arrows and footprints keep their own colour when the faction of the actor is known (see `tinted`).
const UNTINTED = ["ink", "brass", "charm"];
// Night arrows take the faction colour of the actor's role (RoleResponse.type).
const TONE_OF: Record<string, "evil" | "good" | "stealer" | "neutral"> = { GOOD: "good", EVIL: "evil", VICTORY_STEALER: "stealer", NEUTRAL: "neutral" };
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
  const { seats, covered = false, phase, title, subtitle, centre, corner, me, actors = [], targets, selected = null, counts = {}, numbered = [], focus, arrows = [], onTap, plague, scene: sceneOrNot, marks: marksOrNot } = props;
  const scene = covered ? undefined : sceneOrNot;
  const marks = covered ? {} : marksOrNot ?? {};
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
  const toneOf = (username: string): "evil" | "good" | "stealer" | "neutral" | undefined => {
    const role = roleOf.get(username);
    const type = role ? roles?.get(role)?.type : undefined;
    return !covered && type ? TONE_OF[type] : undefined;
  };
  // where each token is now: its home (the other seat when swapped), or beside its host when it is out of home
  const partnerOf = (u: string) => {
    const p = scene?.swap?.[0] === u ? scene.swap[1] : scene?.swap?.[1] === u ? scene.swap[0] : undefined;
    return p && positions.has(p) ? p : undefined;
  };
  const homeOf = (u: string) => positions.get(partnerOf(u) ?? u);
  const awayMoves = (scene?.away ?? []).filter((a) => positions.has(a.username) && positions.has(a.host));
  const beside = new Map(
    awayMoves.map((a) => {
      const guests = awayMoves.filter((b) => b.host === a.host);
      return [a.username, besideHost(homeOf(a.host)!, pad, guests.indexOf(a), guests.length)] as const;
    }),
  );
  const tokens = new Map<string, Point>();
  for (const { seat } of placed) tokens.set(seat.username, beside.get(seat.username) ?? homeOf(seat.username)!);
  // a moved token travels from its own seat place, once: its curve bends left of its way, so two swapped tokens pass on opposite sides
  const moveOf = (u: string): { from: Point; mid: Point } | undefined => {
    // an away token leaves its home (the empty seat); a swapped one leaves its own seat
    const from = (awayMoves.some((a) => a.username === u) ? homeOf(u) : positions.get(u))!, to = tokens.get(u)!;
    const dx = to.x - from.x, dy = to.y - from.y, d = Math.hypot(dx, dy);
    if (d < 0.01) return undefined;
    return { from, mid: { x: (from.x + to.x) / 2 - (dy / d) * 0.25 * d, y: (from.y + to.y) / 2 + (dx / d) * 0.25 * d } };
  };
  const absent = new Set(scene?.absent ?? []);
  const awayOf = new Set(awayMoves.map((a) => a.username));
  const watched = new Map((scene?.watched ?? []).map((w) => [w.username, w.icon]));
  const footprints: Footprint[] = [
    ...awayMoves.map((a) => ({ from: homeOf(a.username)!, to: tokens.get(a.username)!, tone: toneOf(a.username) ?? "neutral", invite: a.kind === "invite" })),
    ...(scene?.trails ?? []).filter((t) => positions.has(t.from) && positions.has(t.to)).map((t) => ({ from: homeOf(t.from)!, to: tokens.get(t.to)!, tone: toneOf(t.from) ?? "neutral" })),
  ];
  // night arrows take the actor's faction colour
  const tinted = [...arrows, ...(scene?.arrows ?? [])].map((a) => {
    if (UNTINTED.includes(a.tone)) return a;
    const tone = toneOf([a.from].flat()[0]);
    return tone ? { ...a, tone } : a;
  });

  return (
    <div ref={ref} className={cn("tbl-stage", phase === "NIGHT" ? "tbl-night" : "tbl-day")} role="group" aria-label={plural(t, "game.table.label", alive)}>
      <div className="tbl-fire" aria-hidden="true" />
      <Centre title={title} subtitle={subtitle} centre={centre} />
      <Footprints paths={footprints} pad={pad} />
      <ArrowLayer arrows={inFixedOrder(tinted)} tokens={tokens} places={positions} pad={pad} />
      {plagueDeaths.map(({ seat, from, next }) => (
        <PlagueSpread key={seat.username} username={seat.username} table={table} from={from} to={next.map((j) => placed[j].point)} />
      ))}
      <ScenePlaces
        empties={awayMoves.map((a) => ({ username: a.username, at: homeOf(a.username)!, kind: a.kind, of: partnerOf(a.username) }))}
        swapped={seats.filter((s) => partnerOf(s.username) && !awayOf.has(s.username)).map((s) => ({ at: tokens.get(s.username)!, of: partnerOf(s.username)! }))}
        lights={(scene?.watched ?? []).map((w) => tokens.get(w.username)).filter((p): p is Point => !!p)}
      />
      {placed.map(({ seat }) => {
        const token = tokens.get(seat.username)!;
        const move = moveOf(seat.username);
        return (
        <Seat
          key={move ? `${seat.username}@${token.x},${token.y}` : seat.username}
          username={seat.username}
          position={token}
          move={move}
          away={awayOf.has(seat.username) || absent.has(seat.username)}
          absent={absent.has(seat.username)}
          placeOf={partnerOf(seat.username)}
          mark={marks[seat.username]}
          disguised={!!scene?.disguised.includes(seat.username)}
          watched={watched.get(seat.username)}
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
        );
      })}
      {corner && <div className="absolute top-0 right-0 z-20">{corner}</div>}
    </div>
  );
}
