import NumberFlow from "@number-flow/react";
import type { RoleName } from "@/api/types";
import { RoleCard, CardBack, useUserColor } from "@/components/lupus";
import { cn } from "@/lib/utils";
import { plural, useI18n, type TranslateFn } from "@/i18n";
import type { CSSProperties } from "react";
import type { Point } from "./geometry";
import type { PlagueTarget } from "../play/playState";
import { SeatMarks } from "./SeatMarks";
import type { SeatMark } from "./nightScene";
import { PlagueDeath, PlagueMask, PlagueSmoke } from "./PlagueMask";
import { PlagueReport } from "./PlagueReport";

export type SeatProps = {
  username: string;
  position: Point;
  dead: boolean;
  plagued: boolean; // dead of the plague: the mask is shown over the skull's token
  role: RoleName | null; // only the roles the viewer may see
  anointed: boolean; // alive and anointed by the plague (public)
  caught: boolean; // anointed next to a plague death: its mask pops in
  table: string; // identity of the table (see plagueMemory.ts)
  /** a day plague report on this seat: the mask becomes the report button (a sibling of the token) */
  report?: { target: PlagueTarget; sending: boolean; onReport: () => void };
  covered: boolean; // face down even if the role is known
  votes?: number; // undefined = no badge; 0 is shown (a votable player with no votes yet)
  order?: number; // position among the victims of a berserk attack, shown in the same badge as the votes
  mine: boolean;
  glow: boolean; // can act now
  target: boolean; // valid target
  selected: boolean;
  /** faction of the selected seat, for its ring; undefined = role not visible */
  tone?: "evil" | "good" | "stealer" | "neutral" | "ink";
  tappable: boolean;
  interactive: boolean; // the table takes taps: only then are the other seats dimmed
  faded: boolean; // not in the step's focus (e.g. not taken to the ballot)
  onTap: () => void;
  /** out of home (away or absent): the token is moved or dimmed, the label says so */
  away?: boolean;
  absent?: boolean; // out of home, destination unknown to the viewer: the token is dimmed
  /** swapped: the name of the seat the token stands on */
  placeOf?: string;
  /** the token travels from its own seat place (`from`) on a curve through `mid`, once */
  move?: { from: Point; mid: Point };
  mark?: SeatMark;
  disguised: boolean;
  watched?: "watch" | "track";
};

const initials = (name: string) => (name.match(/[A-Za-z0-9]/g) ?? ["?"]).slice(0, 2).join("").toUpperCase();

/** Accessible name: the username plus the states, e.g. "Kevin, you, 2 votes, valid target". */
function seatLabel(t: TranslateFn, { username, dead, plagued, anointed, mine, votes, order, target, selected, away, absent, placeOf, mark, disguised, watched }: Pick<SeatProps, "username" | "dead" | "plagued" | "anointed" | "mine" | "votes" | "order" | "target" | "selected" | "away" | "absent" | "placeOf" | "mark" | "disguised" | "watched">) {
  return [username, dead && t(plagued ? "game.seat.plagued" : "game.seat.dead"), anointed && t("game.seat.anointed"), mine && t("game.you"), votes !== undefined && votes > 0 && plural(t, "game.seat.votes", votes), order !== undefined && t("game.seat.order", { n: order }), target && t("game.seat.target"), selected && t("game.seat.selected"), (away || absent) && t("game.seat.away"), placeOf && t("game.scene.placeOf", { name: placeOf }), mark?.charmed && t("game.seat.charmed"), mark?.hunted && t("game.seat.hunted"), mark?.bet && t("game.seat.bet"), mark?.points && t("game.seat.points", { done: mark.points.done, needed: mark.points.needed }), disguised && t("game.seat.disguised"), watched && t(watched === "track" ? "game.seat.tracked" : "game.seat.watched")]
    .filter(Boolean)
    .join(", ");
}

/** Token content: a skull when dead, otherwise the initials. */
function TokenFace({ username, dead }: { username: string; dead: boolean }) {
  return dead ? <i className="fas fa-skull text-[15px]" aria-hidden="true" /> : <>{initials(username)}</>;
}

/** Vote count badge (or the order of a berserk victim), top-left, wax seal. */
function VoteBadge({ votes }: { votes?: number }) {
  if (votes === undefined) return null;
  return (
    <span className="tbl-badge tbl-badge-votes" aria-hidden="true">
      <NumberFlow value={votes} />
    </span>
  );
}

/**
 * Role as a small card, tucked at the bottom-right of the token. Face down when the role is unknown; a known role flips
 * face up/down with the viewer's own card (`covered`).
 */
function RoleBadge({ role, covered }: { role: RoleName | null; covered: boolean }) {
  if (role === null) {
    return <CardBack size="sm" className="pointer-events-none absolute -right-4 -bottom-3 w-7 rotate-6 rounded-md p-px" />;
  }
  return (
    <span className="pointer-events-none absolute -right-4 -bottom-3 aspect-[5/7] w-7 rotate-6 [perspective:300px]">
      <span
        className={cn(
          "absolute inset-0 transition-transform duration-500 [transform-style:preserve-3d] motion-reduce:transition-none",
          !covered && "[transform:rotateY(180deg)]",
        )}
      >
        <CardBack size="sm" className="absolute inset-0 size-full rounded-md p-px [backface-visibility:hidden]" />
        <RoleCard
          role={role}
          size="sm"
          decorative
          className="absolute inset-0 size-full gap-0 rounded-md border p-0.5 [backface-visibility:hidden] [transform:rotateY(180deg)] [&_i]:text-[10px]"
        />
      </span>
    </span>
  );
}

/** One seat: a token (a button when tappable), the name below it, and the badges. */
export function Seat(props: SeatProps) {
  const { username, position, dead, plagued, role, anointed, caught, table, report, covered, votes, order, mine, glow, target, selected, tone, tappable, interactive, faded, onTap, absent, move, mark, disguised, watched } = props;
  const { t } = useI18n();
  const { bg, ink } = useUserColor(username);
  // a dead player who can be chosen now (the medium's target) is not faded
  return (
    <div
      className={cn("absolute", dead && !glow && !selected && !target && "opacity-50", move && "tbl-moving")}
      style={
        {
          left: `${position.x}%`,
          top: `${position.y}%`,
          transform: "translate(-50%, -50%)",
          ...(move && { "--tbl-x0": `${move.from.x}%`, "--tbl-y0": `${move.from.y}%`, "--tbl-xm": `${move.mid.x}%`, "--tbl-ym": `${move.mid.y}%` }),
        } as CSSProperties
      }
    >
      {anointed && <PlagueSmoke />}
      <button
        type="button"
        aria-label={seatLabel(t, props)}
        disabled={!tappable}
        onClick={onTap}
        className={cn(
          "lf-token tbl-seat text-sm",
          glow && "tbl-glow",
          target && "tbl-target",
          selected && "tbl-selected",
          tone && `tbl-sel-${tone}`,
          mine && "tbl-mine",
          (((interactive && !tappable && !glow && !target) || faded) && !dead) && "tbl-seat-disabled",
          absent && "tbl-absent",
        )}
        style={{ backgroundColor: dead ? "#6b6259" : bg, color: dead ? undefined : ink }}
      >
        <TokenFace username={username} dead={dead} />
        {plagued && <PlagueDeath username={username} table={table} />}
        <RoleBadge role={role} covered={covered} />
        <SeatMarks mark={mark} disguised={disguised} watched={watched} />
        {anointed && !report && <PlagueMask username={username} table={table} caught={caught} />}
        <VoteBadge votes={votes ?? order} />
      </button>
      {report && <PlagueReport username={username} target={report.target} sending={report.sending} onReport={report.onReport} caught={caught} table={table} />}
      <span className="tbl-text-shadow pointer-events-none absolute left-1/2 top-full mt-0.5 -translate-x-1/2 whitespace-nowrap text-xs leading-tight font-bold" aria-hidden="true">
        {username}
        {mine && ` (${t("game.you")})`}
      </span>
    </div>
  );
}
