import { FACTIONS, UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import type { ActionRow } from "./actionRows";

/** The Actions panel: the powers the viewer may read, grouped by phase, newest first; each group has a heading (Day 2, Night 2, ...). Each line: who did what to whom, and the private outcome (wolf / not a wolf / blocked). No round icon per line. */
export function InsightsPanel({ rows }: { rows: ActionRow[] }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  if (rows.length === 0) {
    return <p className="text-lf-ink2">{t("game.insights.empty")}</p>;
  }

  // rows arrive sorted: one group per phase, in the same order
  const phases = [...new Map(rows.map((r) => [`${r.round}-${r.night}`, r])).values()];
  return (
    <div className="space-y-3">
      {phases.map(({ round, night }) => (
        <section key={`${round}-${night}`}>
          <h4 className="flex items-center gap-1.5 font-lf-heading text-sm font-bold text-lf-ink2">
            <i className={cn("fas text-xs", night ? "fa-moon" : "fa-sun")} aria-hidden="true" />
            {t(night ? "game.title.night" : "game.story.day", { round })}
          </h4>
          <ul className="divide-y divide-lf-brass/30">
            {rows.filter((r) => r.round === round && r.night === night).map((row, i) => {
              // a plague with a public target: anointed (night, no actor) or dead of the plague (day); an ANOINTED row is the contagion
              const plague = row.type === "PLAGUE" && row.target !== null && (!row.night || row.actors.length === 0);
              const anointed = row.type === "ANOINTED";
              const subject = plague ? row.target : row.actors[0];
              return (
        <li key={i} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-1.5 py-1.5 text-sm">
          <span className="flex min-w-0 items-center gap-1.5">
            {subject && <UserToken username={subject} size="sm" />}
            <span className="min-w-0 break-words">
              {plague || anointed ? (
                <>
                  <b>{subject}</b> <span className="text-lf-rubric">{t(anointed || row.night ? "game.log.anointed" : "game.log.plagued")}</span>
                </>
              ) : (
              <>
              <b>{row.actors.join(", ")}</b>
              {row.type !== null && row.type !== "ANOINTED" && (
                <>
                  {" "}
                  <span className="text-lf-rubric">
                    {row.type === "STAKE" ? t("game.log.stake") : row.type === "LAST_CHANCE" ? t("game.log.saved") : row.type === "MAUL" && row.actors.length > 1 ? t("verb.MAUL_MANY") : verbLabel[row.type]}
                  </span>
                  {row.type !== "STAKE" && row.type !== "LAST_CHANCE" && (
                    <>
                      {" "}
                      <b>{row.target ?? t("game.log.nobody")}</b>
                    </>
                  )}
                </>
              )}
              </>
              )}
            </span>
          </span>
          {row.wolf !== null ? (
            <span
              title={t(row.wolf ? "game.log.wolf" : "game.log.notWolf")}
              className={cn("grid size-6 place-items-center rounded-full text-[11px]", row.wolf ? "bg-lf-wax text-lf-wax-text" : "bg-lf-faction-good text-lf-faction-good-ink")}
            >
              <i className={cn("fas", row.wolf ? FACTIONS.EVIL.icon : FACTIONS.GOOD.icon)} aria-hidden="true" />
              <span className="sr-only">{t(row.wolf ? "game.log.wolf" : "game.log.notWolf")}</span>
            </span>
          ) : row.blocked ? (
            <span title={t("game.log.blocked")} className="grid size-6 place-items-center rounded-full bg-lf-ink2/15 text-[11px] text-lf-ink2">
              <i className="fas fa-ban" aria-hidden="true" />
              <span className="sr-only">{t("game.log.blocked")}</span>
            </span>
          ) : row.type === "STAKE" ? (
            <span className="grid size-6 place-items-center rounded-full bg-lf-wax text-[11px] text-lf-wax-text" aria-hidden="true">
              <i className="fas fa-fire-alt" />
            </span>
          ) : null}
        </li>
              );
            })}
          </ul>
        </section>
      ))}
    </div>
  );
}
