import type { ReactNode } from "react";
import type { S } from "@/api/types";
import { Countdown } from "./Countdown";
import { plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { GameTable, type GameTableProps } from "./table/GameTable";
import type { SeatMark } from "./table/nightScene";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];

/**
 * Page heading: "Night 2" and the subphase.
 * In the final ballot (BALLOT_2) it also states the tie rule: wolves win if the setting TIE_WOLVES_WIN is on,
 * otherwise a random tied player goes to the pyre.
 */
export function RoundHeader({ status }: { status: Status }) {
  const { stepTitle } = useLabels();
  const { t } = useI18n();
  return (
    <header className="flex flex-col gap-1">
      <h1 className="font-lf-title text-3xl leading-tight font-bold sm:text-4xl">
        {stepTitle(status.subphase, status.round)}
      </h1>
      {status.subphase === "BALLOT_2" && !status.winner && (
        <p className="text-sm font-bold text-lf-rubric">
          {t(status.settings.includes("TIE_WOLVES_WIN") ? "game.tie.wolves" : "game.tie.random")}
        </p>
      )}
    </header>
  );
}

type Play = Partial<Pick<GameTableProps, "actors" | "targets" | "tappable" | "selected" | "arrows" | "counts" | "numbered" | "onTap" | "plague" | "scene">>;

/**
 * The round table fed from the game state. `play` carries the tapping state of the play form
 * (or the live votes); without it the table is read only.
 * `covered` turns every card on the table face down (the viewer's own card is face down).
 * `corner` goes in the table's top-right corner.
 * `victims`: the usernames the plague killed by day (see plagueVictims); a dead one of them shows the plague mask.
 * `marks`: the seat marks (see seatMarks), drawn on the seats.
 */
export function Board({
  status,
  players,
  me,
  play = {},
  covered,
  corner,
  victims,
  marks,
}: {
  status: Status;
  players: Player[];
  me?: string;
  play?: Play;
  covered?: boolean;
  corner?: ReactNode;
  victims?: Set<string>;
  marks?: Record<string, SeatMark>;
}) {
  const { t } = useI18n();
  const { subphaseLabel } = useLabels();
  const seats = [...players]
    .sort((a, b) => a.seat - b.seat)
    .map((p) => ({ username: p.username, dead: p.dead, role: p.role, anointed: p.anointed, plagued: p.dead && !!victims?.has(p.username) }));
  const alive = seats.filter((s) => !s.dead).length;

  return (
    <GameTable
      seats={seats}
      covered={covered}
      phase={status.phase}
      title={t("game.round", { n: status.round })}
      subtitle={`${subphaseLabel[status.subphase]} · ${plural(t, "game.alive", alive)}`}
      centre={!status.winner && status.deadline ? <Countdown deadline={status.deadline} /> : undefined}
      me={me}
      corner={corner}
      marks={marks}
      {...play}
    />
  );
}
