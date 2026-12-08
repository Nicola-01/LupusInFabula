import type { S } from "@/api/types";
import { UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

/** The master's private answers to this player: what they learned and who was blocked. */
export function InsightsPanel({ data }: { data: S["InsightsResponse"] }) {
  const { t } = useI18n();
  const { actionLabel } = useLabels();
  if (data.insights.length === 0 && data.blocked.length === 0) {
    return <p className="text-lf-ink2">{t("game.insights.empty")}</p>;
  }

  return (
    <ul className="flex flex-col gap-2">
      {data.insights.map((ins, i) => (
        <li key={`i-${i}`} className="flex flex-wrap items-center gap-2">
          <span className="font-lf-heading text-sm text-lf-ink2">{t("game.round", { n: ins.round })}</span>
          <UserToken username={ins.player} size="sm" />
          <span>
            {t("game.insights.line", { action: actionLabel[ins.type], target: ins.target })}{" "}
            <b className={ins.wolf ? "text-lf-wax" : "text-lf-faction-good"}>
              {t(ins.wolf ? "game.verdict.wolf" : "game.verdict.notWolf")}
            </b>
          </span>
        </li>
      ))}
      {data.blocked.map((b, i) => (
        <li key={`b-${i}`} className="flex flex-wrap items-center gap-2">
          <span className="font-lf-heading text-sm text-lf-ink2">{t("game.round", { n: b.round })}</span>
          <UserToken username={b.player} size="sm" />
          <span>{t("game.insights.blocked", { player: b.player })}</span>
        </li>
      ))}
    </ul>
  );
}
