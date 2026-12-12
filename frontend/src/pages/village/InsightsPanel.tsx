import type { S } from "@/api/types";
import { FACTIONS, UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";

/** The master's private answers to this player: what they learned and who was blocked. */
export function InsightsPanel({ data }: { data: S["InsightsResponse"] }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  if (data.insights.length === 0 && data.blocked.length === 0) {
    return <p className="text-lf-ink2">{t("game.insights.empty")}</p>;
  }

  return (
    <ul className="divide-y divide-lf-brass/30">
      {data.insights.map((ins, i) => (
        <li key={`i-${i}`} className="grid grid-cols-[2.25rem_minmax(0,1fr)_auto] items-center gap-1.5 py-1.5 text-sm">
          <span className="inline-flex items-center gap-1 font-lf-heading text-sm text-lf-ink2">
            <i className="fas fa-moon text-xs" aria-hidden="true" />
            <span aria-hidden="true">{ins.round}</span>
            <span className="sr-only">{t("game.title.night", { round: ins.round })}</span>
          </span>
          <span className="flex min-w-0 items-center gap-1.5">
            <UserToken username={ins.player} size="sm" />
            <span className="truncate">
              <b>{ins.player}</b> <span className="text-lf-rubric">{verbLabel[ins.type]}</span> <b>{ins.target}</b>
            </span>
          </span>
          <span
            title={t(ins.wolf ? "game.log.wolf" : "game.log.notWolf")}
            className={cn("grid size-6 place-items-center rounded-full text-[11px]", ins.wolf ? "bg-lf-wax text-lf-wax-text" : "bg-lf-faction-good text-lf-faction-good-ink")}
          >
            <i className={cn("fas", ins.wolf ? FACTIONS.EVIL.icon : FACTIONS.GOOD.icon)} aria-hidden="true" />
            <span className="sr-only">{t(ins.wolf ? "game.log.wolf" : "game.log.notWolf")}</span>
          </span>
        </li>
      ))}
      {data.blocked.map((b, i) => (
        <li key={`b-${i}`} className="grid grid-cols-[2.25rem_minmax(0,1fr)_auto] items-center gap-1.5 py-1.5 text-sm">
          <span className="inline-flex items-center gap-1 font-lf-heading text-sm text-lf-ink2">
            <i className="fas fa-moon text-xs" aria-hidden="true" />
            <span aria-hidden="true">{b.round}</span>
            <span className="sr-only">{t("game.title.night", { round: b.round })}</span>
          </span>
          <span className="flex min-w-0 items-center gap-1.5">
            <UserToken username={b.player} size="sm" />
            <b className="truncate">{b.player}</b>
          </span>
          <span
            title={t("game.log.blocked")}
            className="grid size-6 place-items-center rounded-full bg-lf-ink2/15 text-[11px] text-lf-ink2"
          >
            <i className="fas fa-ban" aria-hidden="true" />
            <span className="sr-only">{t("game.log.blocked")}</span>
          </span>
        </li>
      ))}
    </ul>
  );
}
