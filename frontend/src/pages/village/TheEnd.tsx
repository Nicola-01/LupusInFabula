import { useEffect, useState } from "react";
import { Link } from "react-router";
import type { RoleType, S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Ornament, Panel, RoleCard, UserToken, factionOf } from "@/components/lupus";
import { useFitText } from "@/components/lupus/useFitText";
import { useRoles } from "@/lib/useRoles";
import { cn } from "@/lib/utils";
import { formatDate, useI18n } from "@/i18n";

type Status = S["GameStatusResponse"];
type Player = S["GamePlayerResponse"];

// one entrance, in order: the panel, the title settling, then the text, the winners one by one
const ENTRANCE = "animate-in fade-in fill-mode-both motion-reduce:animate-none";

/** A winner's name on one line in a fixed-width box: long names get a smaller font. */
function WinnerName({ name }: { name: string }) {
  const ref = useFitText<HTMLSpanElement>(9, 14, name);
  return (
    <span ref={ref} className="block h-5 w-full overflow-hidden text-center font-lf-heading leading-5 whitespace-nowrap">
      {name}
    </span>
  );
}

/** Game over chapter: the winners. The story of the game is the timeline above, the revealed roles are on the table below. */
export function TheEnd({ status, players, canRepeat }: { status: Status; players: Player[]; canRepeat: boolean }) {
  const roles = useRoles();
  const { t, lang } = useI18n();
  // the entrance plays once: the panel is hidden and shown again when the storyline moves (Activity), without replaying it
  const [intro, setIntro] = useState(true);
  useEffect(() => {
    const id = setTimeout(() => setIntro(false), 2500);
    return () => clearTimeout(id);
  }, []);
  const IN = intro ? ENTRANCE : "";
  const winner = status.winner;
  if (!winner) return null;

  // the API gives each role's winning side; players of that side share the win
  const winners = players.filter((p) => p.role && roles?.get(p.role)?.withWhoWins === winner);
  // the winners' side, from their roles (none on a draw)
  const winnerType = winners[0]?.role ? roles?.get(winners[0].role)?.type : undefined;
  const faction = winnerType ? factionOf(winnerType as RoleType) : null;

  return (
    <Panel className={cn("flex flex-col items-center gap-4 p-6 text-center sm:p-8", IN, "zoom-in-95 duration-500")}>
      <p className={cn("font-lf-heading text-xs uppercase tracking-[.2em] text-lf-rubric", IN, "slide-in-from-bottom-1 duration-500 delay-300")}>{t("game.end.chapter")}</p>
      <h1 className={cn("font-lf-title text-4xl font-bold sm:text-5xl", IN, "zoom-in-[1.15] duration-1000 delay-500")}>{t("game.end.title")}</h1>
      <Ornament className={cn("w-full max-w-xs", IN, "duration-700 delay-1000")} />
      {faction && (
        <span
          aria-hidden="true"
          className={cn(IN, "zoom-in-50 duration-500 delay-1000 grid size-14 place-items-center rounded-full text-2xl shadow-md ring-2 ring-lf-brass ring-offset-2 ring-offset-lf-paper")}
          style={{ backgroundColor: faction.color, color: faction.ink }}
        >
          <i className={cn("fas", faction.icon)} />
        </span>
      )}
      <p className={cn("text-lg font-lf-heading font-bold", IN, "slide-in-from-bottom-2 duration-700 delay-1000")} style={faction ? { color: faction.color } : undefined}>{t(`game.win.${winner}`)}</p>
      {winners.length > 0 && (
        <div className="flex flex-wrap justify-center gap-x-2 gap-y-3">
          {winners.map((p, i) => (
            <span key={p.username} className={cn(IN, "zoom-in-50 duration-500")} style={intro ? { animationDelay: `${1300 + i * 120}ms` } : undefined}>
              <span className="flex w-24 flex-col items-center gap-1.5">
                <span className="relative">
                  <UserToken username={p.username} size="md" />
                  {p.role && (
                    <RoleCard role={p.role} size="sm" decorative className="absolute -right-4 -bottom-3 w-7 rotate-6 gap-0 rounded-md border p-0.5 [&_i]:text-[10px]" />
                  )}
                </span>
                <WinnerName name={p.username} />
              </span>
            </span>
          ))}
        </div>
      )}
      <p className={cn("text-sm text-lf-ink2", IN, "duration-700 delay-[1500ms]")}>
        {t("game.end.started", { date: formatDate(status.startedAt, lang) })}
        {status.endedAt && <> · {t("game.end.ended", { date: formatDate(status.endedAt, lang) })}</>}
      </p>
      {canRepeat && (
        <Button asChild variant="outline" className={cn("min-h-11", IN, "duration-700 delay-[1500ms]")}>
          <Link to={`/village/new?from=${status.publicId}&step=summary`}>
            <i className="fas fa-redo" aria-hidden="true" />
            {t("game.end.again")}
          </Link>
        </Button>
      )}
    </Panel>
  );
}
