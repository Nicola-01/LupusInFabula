import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { FACTIONS, Panel, UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";

/** Result of the last action you sent: deaths, the stake, checks, the winner. Dismissable. */
export function PlayOutcome({ result: r, onClose }: { result: S["PlayResponse"]; onClose: () => void }) {
  const { t } = useI18n();
  const { winnerLabel, stepTitle } = useLabels();

  return (
    <Panel className="relative p-4 text-sm">
      <div className="flex flex-wrap items-baseline gap-x-3 pr-8">
        <p className="font-lf-heading text-base font-bold">{t("game.result.title")}</p>
        <p className="text-xs text-lf-ink2">{t("game.result.next", { step: stepTitle(r.subphase, r.round) })}</p>
      </div>
      <Button size="icon" variant="ghost" className="absolute top-2 right-2 size-8" aria-label={t("common.close")} onClick={onClose}>
        <i className="fas fa-times" aria-hidden="true" />
      </Button>
      <ul className="mt-2 divide-y divide-lf-brass/30">
        {r.winner && (
          <li className="flex items-center gap-2 py-1.5">
            <i className="fas fa-crown w-4 text-center text-lf-brass" aria-hidden="true" />
            <b className="font-lf-heading">{t("game.result.winner", { winner: winnerLabel[r.winner] })}</b>
          </li>
        )}
        {r.deaths.map((name) => (
          <li key={`d-${name}`} className="flex items-center gap-2 py-1.5">
            <i className="fas fa-skull w-4 text-center text-lf-wax" aria-hidden="true" />
            <span className="inline-flex items-center gap-1.5 grayscale">
              <UserToken username={name} size="sm" />
              <b className="line-through decoration-lf-wax">{name}</b>
            </span>
            <span className="text-xs text-lf-wax">{name === r.eliminated ? t("game.result.stake") : t("game.players.dead")}</span>
          </li>
        ))}
        {r.deaths.length === 0 && (
          <li className="flex items-center gap-2 py-1.5 text-lf-ink2">
            <i className="fas fa-skull w-4 text-center opacity-40" aria-hidden="true" />
            {t("game.result.noDeaths")}
          </li>
        )}
        {r.eliminated && !r.deaths.includes(r.eliminated) && (
          <li className="flex items-center gap-2 py-1.5">
            <i className="fas fa-fire-alt w-4 text-center text-lf-wax" aria-hidden="true" />
            <UserToken username={r.eliminated} size="sm" />
            <span>{t("game.result.eliminated", { name: r.eliminated })}</span>
          </li>
        )}
        {r.candidates.length > 0 && (
          <li className="flex flex-wrap items-center gap-2 py-1.5">
            <i className="fas fa-balance-scale w-4 text-center text-lf-ink2" aria-hidden="true" />
            <span className="text-lf-ink2">{t("game.result.runoff")}</span>
            {r.candidates.map((c) => (
              <span key={c} className="inline-flex items-center gap-1.5">
                <UserToken username={c} size="sm" />
                <b>{c}</b>
              </span>
            ))}
          </li>
        )}
        {r.insights.map((i, k) => (
          <li key={`i-${i.player}-${i.target}-${k}`} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-2 py-1.5">
            <span className="flex min-w-0 items-center gap-1.5">
              <UserToken username={i.player} size="sm" />
              <span className="truncate">
                <b>{i.player}</b> <span aria-hidden="true">→</span> <b>{i.target}</b>
              </span>
            </span>
            <span
              title={t(i.wolf ? "game.log.wolf" : "game.log.notWolf")}
              className={cn("grid size-6 place-items-center rounded-full text-[11px]", i.wolf ? "bg-lf-wax text-lf-wax-text" : "bg-lf-faction-good text-lf-faction-good-ink")}
            >
              <i className={cn("fas", i.wolf ? FACTIONS.EVIL.icon : FACTIONS.GOOD.icon)} aria-hidden="true" />
              <span className="sr-only">{t(i.wolf ? "game.log.wolf" : "game.log.notWolf")}</span>
            </span>
          </li>
        ))}
        {r.toldBlocked.length > 0 && (
          <li className="flex items-center gap-2 py-1.5">
            <i className="fas fa-ban w-4 text-center text-lf-ink2" aria-hidden="true" />
            <span>{t("game.result.blocked", { list: r.toldBlocked.join(", ") })}</span>
          </li>
        )}
      </ul>
    </Panel>
  );
}
