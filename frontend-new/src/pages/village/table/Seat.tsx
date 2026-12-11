import NumberFlow from "@number-flow/react";
import type { RoleName } from "@/api/types";
import { RoleCard, CardBack, useUserColor } from "@/components/lupus";
import { cn } from "@/lib/utils";
import { plural, useI18n, type TranslateFn } from "@/i18n";
import type { Point } from "./geometry";

export type SeatProps = {
  username: string;
  position: Point;
  dead: boolean;
  role: RoleName | null; // only the roles the viewer may see
  votes: number;
  mine: boolean;
  glow: boolean; // can act now
  target: boolean; // valid target
  selected: boolean;
  tappable: boolean;
  onTap: () => void;
};

const initials = (name: string) => (name.match(/[A-Za-z0-9]/g) ?? ["?"]).slice(0, 2).join("").toUpperCase();

/** Accessible name: the username plus the states, e.g. "Kevin, you, 2 votes, valid target". */
function seatLabel(t: TranslateFn, { username, dead, mine, votes, target, selected }: Pick<SeatProps, "username" | "dead" | "mine" | "votes" | "target" | "selected">) {
  return [username, dead && t("game.seat.dead"), mine && t("game.you"), votes > 0 && plural(t, "game.seat.votes", votes), target && t("game.seat.target"), selected && t("game.seat.selected")]
    .filter(Boolean)
    .join(", ");
}

/** Token content: a skull when dead, otherwise the initials. */
function TokenFace({ username, dead }: { username: string; dead: boolean }) {
  return dead ? <i className="fas fa-skull text-[15px]" aria-hidden="true" /> : <>{initials(username)}</>;
}

/** Vote count badge, top-left, wax seal. */
function VoteBadge({ votes }: { votes: number }) {
  if (votes <= 0) return null;
  return (
    <span className="tbl-badge tbl-badge-votes" aria-hidden="true">
      <NumberFlow value={votes} />
    </span>
  );
}

/** Role as a small card, tucked at the bottom-right of the token; face down when the viewer may not see it (or has covered their own card). */
function RoleBadge({ role }: { role: RoleName | null }) {
  if (role === null) {
    return <CardBack size="sm" className="pointer-events-none absolute -right-4 -bottom-3 w-7 rotate-6 rounded-md border p-0.5" />;
  }
  return (
    <RoleCard
      role={role}
      size="sm"
      decorative
      className="pointer-events-none absolute -right-4 -bottom-3 w-7 rotate-6 gap-0 rounded-md border p-0.5 [&_i]:text-[10px]"
    />
  );
}

/** One seat: a token (a button when tappable), the name below it, and the badges. */
export function Seat(props: SeatProps) {
  const { username, position, dead, role, votes, mine, glow, target, selected, tappable, onTap } = props;
  const { t } = useI18n();
  const { bg, ink } = useUserColor(username);
  return (
    <div className="absolute" style={{ left: `${position.x}%`, top: `${position.y}%`, transform: "translate(-50%, -50%)" }}>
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
          mine && "tbl-mine",
          !tappable && !glow && !target && "tbl-seat-disabled",
        )}
        style={{ backgroundColor: dead ? "#6b6259" : bg, color: dead ? undefined : ink }}
      >
        <TokenFace username={username} dead={dead} />
        <RoleBadge role={role} />
        <VoteBadge votes={votes} />
      </button>
      <span className="tbl-text-shadow pointer-events-none absolute left-1/2 top-full mt-0.5 -translate-x-1/2 whitespace-nowrap text-xs leading-tight font-bold" aria-hidden="true">
        {username}
        {mine && ` (${t("game.you")})`}
      </span>
    </div>
  );
}
