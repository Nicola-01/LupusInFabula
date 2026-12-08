import { Link } from "react-router";
import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Ornament, Panel, UserToken } from "@/components/lupus";
import { useRoles } from "@/lib/useRoles";
import { formatDate, useI18n } from "@/i18n";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];

/** Game over chapter: the winners and the way out. The story of the game is the timeline above, the revealed roles are on the table below. */
export function TheEnd({
  status,
  players,
  onWatch,
}: {
  status: Status;
  players: Player[];
  onWatch: () => void;
}) {
  const roles = useRoles();
  const { t, lang } = useI18n();
  const winner = status.winner;
  if (!winner) return null;

  // the API gives each role's winning side; players of that side share the win
  const winners = players.filter((p) => p.role && roles?.get(p.role)?.withWhoWins === winner);

  return (
    <div className="flex flex-col gap-4">
      <Panel className="flex flex-col items-center gap-4 p-6 text-center sm:p-8">
        <p className="font-lf-heading text-xs uppercase tracking-[.2em] text-lf-rubric">{t("game.end.chapter")}</p>
        <h1 className="font-lf-title text-4xl font-bold sm:text-5xl">{t("game.end.title")}</h1>
        <Ornament className="w-full max-w-xs" />
        <p className="text-lg">{t(`game.win.${winner}`)}</p>
        {winners.length > 0 && (
          <div className="flex flex-wrap justify-center gap-2">
            {winners.map((p) => (
              <UserToken key={p.username} username={p.username} size="md" />
            ))}
          </div>
        )}
        <p className="text-sm text-lf-ink2">
          {t("game.end.started", { date: formatDate(status.startedAt, lang) })}
          {status.endedAt && <> · {t("game.end.ended", { date: formatDate(status.endedAt, lang) })}</>}
        </p>
      </Panel>

      <div className="flex flex-col gap-2 sm:flex-row">
        <Button variant="outline" size="lg" className="min-h-12 flex-1" onClick={onWatch}>
          {t("game.end.watch")}
        </Button>
        <Button asChild size="lg" className="min-h-12 flex-1">
          <Link to="/">{t("game.end.back")}</Link>
        </Button>
      </div>
    </div>
  );
}
