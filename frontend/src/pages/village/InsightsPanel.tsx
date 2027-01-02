import type { S } from "@/api/types";
import { UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { type ActionRow, panelLines } from "./actionRows";
import { LogOutcome } from "./LogOutcome";
import { WolfBadge } from "./WolfBadge";

/** Whether LogOutcome draws anything for this row (same conditions as there), so no empty line is left under the sentence. */
function hasOutcome(row: ActionRow): boolean {
  const worked = !row.blocked && row.outcome === null;
  return row.landedOn !== null || row.outcome !== null || (row.seen !== null && (row.type === "WATCH" || row.type === "TRACK")) || (worked && (row.type === "CHARM" || row.type === "DISGUISE"));
}

/** The Actions panel: the powers the viewer may read, grouped by phase, newest first; each group has a heading (Day 2, Night 2, ...). Each line: who did what to whom, and the private outcome (wolf / not a wolf / blocked). Public plague events of equal neighbours share one line (panelLines). No round icon per line. */
export function InsightsPanel({ rows }: { rows: ActionRow[] }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  if (rows.length === 0) {
    return <p className="text-lf-ink2">{t("game.insights.empty")}</p>;
  }

  // rows arrive sorted: one group per phase, in the same order
  const phases = [...new Map(rows.map((r) => [`${r.round}-${r.night}`, r])).values()];
  return (
    <div className="space-y-5">
      {phases.map(({ round, night }, p) => (
        <section key={`${round}-${night}`}>
          <h4 className="lf-write-in mb-1 flex items-center gap-2 font-lf-heading text-sm font-bold text-lf-ink2" style={{ animationDelay: `${Math.min(p * 2, 10) * 45}ms` }}>
            <i className={cn("fas w-4 text-center text-xs", night ? "fa-moon" : "fa-sun")} aria-hidden="true" />
            {t(night ? "game.title.night" : "game.story.day", { round })}
            <span aria-hidden="true" className="h-px flex-1 bg-lf-brass/40" />
          </h4>
          <ul>
            {panelLines(rows.filter((r) => r.round === round && r.night === night)).map(({ row, event, names }, i) => {
              const outcome = hasOutcome(row) && (
                <span className={cn("mt-1 flex flex-wrap items-center gap-2", event && "basis-full")}>
                  {/* LogOutcome is only given log rows: STAKE and ANOINTED rows have no outcome fields, so it draws nothing for them */}
                  <LogOutcome entry={{ ...row, type: row.type as S["LogEntryResponse"]["type"] }} />
                </span>
              );
              return (
                // the key is the line's content, so only lines that are new mount (and animate) when the card turns or an action arrives
                <li key={`${event ?? row.type}|${names.join()}|${event ? "" : `${row.target}|${row.also.join()}`}`} className="lf-write-in grid grid-cols-[minmax(0,1fr)_auto] items-center gap-1.5 py-1.5 text-sm" style={{ animationDelay: `${Math.min(p * 2 + i, 10) * 45}ms` }}>
                  {event ? (
                    <span className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
                      {names.map((name) => (
                        <span key={name} className="inline-flex min-w-0 items-center gap-1.5">
                          <UserToken username={name} size="sm" />
                          <b className="min-w-0 break-words">{name}</b>
                        </span>
                      ))}
                      <span className={event === "plagued" ? "text-lf-rubric" : "text-lf-ink2"}>
                        {event === "anointed" ? t(names.length > 1 ? "game.log.anointedMany" : "game.log.anointed") : t(names.length > 1 ? "game.log.plaguedMany" : "game.log.plagued")}
                      </span>
                      {outcome}
                    </span>
                  ) : (
                    <span className="flex min-w-0 items-center gap-1.5">
                      {row.actors[0] && <UserToken username={row.actors[0]} size="sm" />}
                      <span className="min-w-0 break-words">
                        <b>{row.actors.join(", ")}</b>
                        {row.type === "VISIT" && row.target === null ? (
                          <>
                            {" "}
                            <span className="text-lf-ink2">{t("game.log.staysHome")}</span>
                          </>
                        ) : (
                          row.type !== null && row.type !== "ANOINTED" && (
                            <>
                              {" "}
                              <span className={row.type === "STAKE" ? "text-lf-rubric" : "text-lf-ink2"}>
                                {row.type === "STAKE" ? t("game.log.stake") : row.type === "LAST_CHANCE" ? t("game.log.saved") : row.type === "MAUL" && row.actors.length > 1 ? t("verb.MAUL_MANY") : verbLabel[row.type]}
                              </span>
                              {row.type !== "STAKE" && row.type !== "LAST_CHANCE" && (
                                <>
                                  {" "}
                                  <b>{row.target ?? t("game.log.nobody")}</b>
                                </>
                              )}
                              {/* the second target: a SWAP's "x <exchange> y", a CHARM's "x, y" */}
                              {row.type === "SWAP" && row.also[0] && (
                                <>
                                  {" "}
                                  <i className="fas fa-exchange-alt" aria-hidden="true" /> <b>{row.also[0]}</b>
                                </>
                              )}
                              {row.type === "CHARM" && row.also.length > 0 && (
                                <>
                                  , <b>{row.also.join(", ")}</b>
                                </>
                              )}
                            </>
                          )
                        )}
                        {outcome}
                      </span>
                    </span>
                  )}
                  {row.wolf !== null ? (
                    <WolfBadge wolf={row.wolf} />
                  ) : row.blocked ? (
                    <span title={t("game.log.blocked")} className="grid size-6 place-items-center rounded-full bg-lf-ink2/15 text-[11px] text-lf-ink2">
                      <i className="fas fa-ban" aria-hidden="true" />
                      <span className="sr-only">{t("game.log.blocked")}</span>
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
