import type { S } from "@/api/types";
import { UserToken } from "@/components/lupus";
import { Badge } from "@/components/ui/badge";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { actorsOf } from "@/pages/replay/buildReplay";

type Log = S["LogEntryResponse"];

/** One chronicle line: who, action, on whom, and the private outcome if any. */
export function LogLine({ log, actors = actorsOf(log) }: { log: Log; actors?: string[] }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  return (
    <li className="flex flex-wrap items-center gap-x-2 gap-y-1 leading-snug">
      {actors.map((a, i) => (
        <span key={a} className="inline-flex items-center gap-1.5">
          <UserToken username={a} size="sm" />
          <b className="font-lf-heading">{a}</b>
          {i < actors.length - 1 && ","}
        </span>
      ))}
      <span className="font-lf-heading text-sm text-lf-rubric">{actors.length > 1 && (log.type === "VOTE" || log.type === "MAUL") ? t(log.type === "VOTE" ? "verb.VOTE_MANY" : "verb.MAUL_MANY") : verbLabel[log.type]}</span>
      {log.target && (
        <span className="inline-flex items-center gap-1.5">
          <UserToken username={log.target} size="sm" />
          <b className="font-lf-heading">{log.target}</b>
        </span>
      )}
      {log.blocked === true && <Badge variant="secondary">{t("game.log.blocked")}</Badge>}
      {log.seenWolf === true && <Badge variant="destructive">{t("game.log.wolf")}</Badge>}
      {log.seenWolf === false && <Badge variant="outline">{t("game.log.notWolf")}</Badge>}
    </li>
  );
}
