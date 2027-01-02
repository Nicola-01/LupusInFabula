import { useId, useState, type ReactNode } from "react";
import { Panel, UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import type { StepResult } from "./stepResult";
import { WolfBadge } from "./WolfBadge";

/**
 * Result of the last closed step, always there (derived from the log, so a reload loses nothing). One row with the title; the lines fold open below it.
 * It opens by itself at every new step; a player who collapses it keeps it collapsed within that step.
 */
export function PlayOutcome({ result, covered }: { result: StepResult | null; covered: boolean }) {
  const { t } = useI18n();
  const { winnerLabel, stepTitle } = useLabels();
  const id = useId();
  const [collapsed, setCollapsed] = useState<string | null>(null);
  if (result === null) return null;

  const key = `${result.round}-${result.subphase}`;
  const open = collapsed !== key;
  const r = result;

  return (
    <Panel className="p-0 text-sm">
      <h2>
        <button
          type="button"
          aria-expanded={open}
          aria-controls={id}
          onClick={() => setCollapsed(open ? key : null)}
          className="flex min-h-11 w-full cursor-pointer items-center gap-2 px-4 text-left font-lf-heading text-base font-bold focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lf-brass"
        >
          <span className="flex-1">{t("game.result.title", { step: stepTitle(r.subphase, r.round) })}</span>
          <i className={cn("fas fa-chevron-down text-xs text-lf-ink2 transition-transform duration-300 motion-reduce:transition-none", open && "rotate-180")} aria-hidden="true" />
        </button>
      </h2>
      <div
        id={id}
        inert={!open}
        className={cn("grid transition-[grid-template-rows] duration-300 ease-out motion-reduce:transition-none", open ? "grid-rows-[1fr]" : "grid-rows-[0fr]")}
      >
        <div className="min-h-0 overflow-hidden">
          <ul className="mx-4 mb-4 divide-y divide-lf-brass/30">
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
            {/* private: a covered card hides the seer's answers and the blocked players, whatever the viewer knows */}
            {covered && r.subphase === "NIGHT" && (
              <Line icon={<i className="fas fa-id-card w-4 text-center text-lf-ink2" aria-hidden="true" />}>
                <span className={TEXT}>
                  <span>{t("game.result.covered")}</span>
                </span>
              </Line>
            )}
            {!covered &&
              r.insights.map((i, k) => (
                <li key={`i-${i.player}-${i.target}-${k}`} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-2 py-1.5">
                  <span className="flex min-w-0 items-center gap-2">
                    <UserToken username={i.player} size="sm" />
                    <span className={TEXT}>
                      <b>{i.player}</b> <span aria-hidden="true">→</span> <b>{i.target}</b>
                    </span>
                  </span>
                  <WolfBadge wolf={i.wolf} />
                </li>
              ))}
            {!covered && r.blocked.length > 0 && (
              <Line icon={<i className="fas fa-ban w-4 text-center text-lf-ink2" aria-hidden="true" />}>
                <span className={TEXT}>
                  <span>{t("game.result.blocked", { list: r.blocked.join(", ") })}</span>
                </span>
              </Line>
            )}
          </ul>
        </div>
      </div>
    </Panel>
  );
}

/** One line of the strip: the icon and the avatar centred on the row; the texts share one baseline. */
function Line({ icon, children, className }: { icon: ReactNode; children: ReactNode; className?: string }) {
  return <li className={cn("flex items-center gap-2 py-1.5", className)}>{icon}{children}</li>;
}

/** The texts of a row: one size, one baseline. */
const TEXT = "flex min-w-0 flex-wrap items-baseline gap-x-2 text-sm";
