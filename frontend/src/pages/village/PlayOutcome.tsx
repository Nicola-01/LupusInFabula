import { useState, type ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { FACTIONS, Panel, UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import type { StepResult } from "./stepResult";

/**
 * Result of the last step (deaths, the stake, the checks, the winner). Always mounted: it opens and closes in 300 ms (rows 0fr <-> 1fr with the opacity),
 * so the content below slides instead of jumping. The last result stays rendered while it closes; a new one just replaces it.
 */
export function PlayOutcome({ result, onClose }: { result: StepResult | null; onClose: () => void }) {
  const [shown, setShown] = useState<StepResult | null>(result);
  if (result !== null && result !== shown) setShown(result);
  const open = result !== null;
  return (
    <div
      inert={!open}
      className={cn(
        "-mx-3 grid transition-[grid-template-rows,opacity,margin] duration-300 ease-out motion-reduce:transition-none",
        open ? "grid-rows-[1fr] opacity-100" : "-mb-4 grid-rows-[0fr] opacity-0", // closed: no gap left by the parent's gap-4
      )}
    >
      {/* the padding keeps the panel's shadow inside the clipped box */}
      <div className="min-h-0 overflow-hidden">
        {shown && (
          <div className="px-3 pt-2 pb-4">
            <OutcomePanel result={shown} onClose={onClose} />
          </div>
        )}
      </div>
    </div>
  );
}

/** One line of the banner: the icon and the avatar centred on the row; the texts share one baseline (see the group below). */
function Line({ icon, children, className }: { icon: ReactNode; children: ReactNode; className?: string }) {
  return <li className={cn("flex items-center gap-2 py-1.5", className)}>{icon}{children}</li>;
}

/** The texts of a row: one size, one baseline. */
const TEXT = "flex min-w-0 flex-wrap items-baseline gap-x-2 text-sm";

function OutcomePanel({ result: r, onClose }: { result: StepResult; onClose: () => void }) {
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
          <Line icon={<i className="fas fa-crown w-4 text-center text-lf-brass" aria-hidden="true" />}>
            <span className={TEXT}>
              <b className="font-lf-heading">{t("game.result.winner", { winner: winnerLabel[r.winner] })}</b>
            </span>
          </Line>
        )}
        {r.deaths.map((name) => (
          <Line key={`d-${name}`} icon={<i className="fas fa-skull w-4 text-center text-lf-wax" aria-hidden="true" />}>
            <span className="inline-flex grayscale">
              <UserToken username={name} size="sm" />
            </span>
            <span className={TEXT}>
              <b className="font-lf-heading line-through decoration-lf-wax">{name}</b>
              <span className="text-lf-wax">{name === r.eliminated ? t("game.result.stake") : t("game.players.dead")}</span>
            </span>
          </Line>
        ))}
        {r.deaths.length === 0 && (
          <Line icon={<i className="fas fa-skull w-4 text-center opacity-40" aria-hidden="true" />} className="text-lf-ink2">
            <span className={TEXT}>{t("game.result.noDeaths")}</span>
          </Line>
        )}
        {r.anointed.map((name) => (
          <Line key={`a-${name}`} icon={<i className="fas fa-biohazard w-4 text-center text-lf-felt" aria-hidden="true" />}>
            <UserToken username={name} size="sm" />
            <span className={TEXT}>
              <b className="font-lf-heading">{name}</b>
              <span>{t("game.log.anointed")}</span>
            </span>
          </Line>
        ))}
        {r.eliminated && !r.deaths.includes(r.eliminated) && (
          <Line icon={<i className="fas fa-fire-alt w-4 text-center text-lf-wax" aria-hidden="true" />}>
            <UserToken username={r.eliminated} size="sm" />
            <span className={TEXT}>
              <span>{t("game.result.eliminated", { name: r.eliminated })}</span>
            </span>
          </Line>
        )}
        {r.candidates.length > 0 && (
          <Line icon={<i className="fas fa-balance-scale w-4 text-center text-lf-ink2" aria-hidden="true" />} className="flex-wrap">
            <span className={cn(TEXT, "items-center")}>
              <span className="text-lf-ink2">{t("game.result.runoff")}</span>
              {r.candidates.map((c) => (
                <span key={c} className="inline-flex items-center gap-1.5">
                  <UserToken username={c} size="sm" />
                  <b>{c}</b>
                </span>
              ))}
            </span>
          </Line>
        )}
        {r.insights.map((i, k) => (
          <li key={`i-${i.player}-${i.target}-${k}`} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-2 py-1.5">
            <span className="flex min-w-0 items-center gap-2">
              <UserToken username={i.player} size="sm" />
              <span className={TEXT}>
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
          <Line icon={<i className="fas fa-ban w-4 text-center text-lf-ink2" aria-hidden="true" />}>
            <span className={TEXT}>
              <span>{t("game.result.blocked", { list: r.toldBlocked.join(", ") })}</span>
            </span>
          </Line>
        )}
      </ul>
    </Panel>
  );
}
