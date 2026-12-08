import type { S } from "@/api/types";
import { UserToken } from "@/components/lupus";
import { Badge } from "@/components/ui/badge";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

type Log = S["LogEntryResponse"];

/** One chronicle line: phase, action, who on whom, and the private outcome if any. */
export function LogLine({ log }: { log: Log }) {
  const { t } = useI18n();
  const { subphaseLabel, actionLabel } = useLabels();
  return (
    <li className="border-l-2 border-lf-brass ps-3 leading-snug">
      <span className="font-lf-heading text-xs uppercase tracking-wide text-lf-rubric">
        {subphaseLabel[log.subphase]}
      </span>
      <p className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <b className="font-lf-heading">{actionLabel[log.type]}</b>
        {log.actor && <UserToken username={log.actor} size="sm" />}
        {log.actor && <span>{log.actor}</span>}
        {log.target && (
          <>
            <span aria-hidden="true">→</span>
            <UserToken username={log.target} size="sm" />
            <span>{log.target}</span>
          </>
        )}
        {log.blocked === true && <Badge variant="secondary">{t("game.log.blocked")}</Badge>}
        {log.seenWolf === true && <Badge variant="destructive">{t("game.log.wolf")}</Badge>}
        {log.seenWolf === false && <Badge variant="outline">{t("game.log.notWolf")}</Badge>}
      </p>
    </li>
  );
}
