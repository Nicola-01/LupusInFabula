import type { S } from "@/api/types";
import { UserToken } from "@/components/lupus";
import { Badge } from "@/components/ui/badge";
import { plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { actorsOf } from "@/pages/replay/buildReplay";
import { LogOutcome } from "./LogOutcome";

type Log = S["LogEntryResponse"];

/** The votes of a step as a tally, most voted first: who was voted, how many votes, who voted (the only badges in the row). */
export function VoteTally({ votes }: { votes: { target: string; voters: string[] }[] }) {
  const { t } = useI18n();
  return (
    <ul className="list-none divide-y divide-lf-brass/30 p-0">
      {votes.map(({ target, voters }) => (
        <li key={target} className="grid grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)] items-center gap-x-4 py-1.5 first:pt-0 last:pb-0">
          <span className="flex min-w-0 items-baseline gap-2.5">
            <b className="truncate font-lf-heading leading-tight" title={target}>{target}</b>
            <span className="shrink-0 text-sm text-lf-rubric">{plural(t, "game.seat.votes", voters.length)}</span>
          </span>
          <span className="flex flex-wrap items-center justify-end gap-1">
            {voters.map((v) => <UserToken key={v} username={v} size="sm" />)}
          </span>
        </li>
      ))}
    </ul>
  );
}

/** One chronicle line (not a vote, see VoteTally): who, action, on whom, and the private outcome if any. `also`: the second target of a merged SWAP or CHARM (see mergePairs). */
export function LogLine({ log, actors = actorsOf(log), also = [] }: { log: Log; actors?: string[]; also?: string[] }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  // a plague row with no visible actor, or a day plague: the public target, anointed (night) or dead of the plague (day)
  if (log.type === "PLAGUE" && log.target && (log.phase === "DAY" || actors.length === 0)) {
    return (
      <li className="flex flex-wrap items-center gap-x-2 gap-y-1 leading-snug">
        <span className="inline-flex items-center gap-1.5">
          <UserToken username={log.target} size="sm" />
          <b className="font-lf-heading">{log.target}</b>
        </span>
        <span className="font-lf-heading text-sm text-lf-rubric">{t(log.phase === "NIGHT" ? "game.log.anointed" : "game.log.plagued")}</span>
      </li>
    );
  }
  const targets = log.target && log.type !== "LAST_CHANCE" ? [log.target, ...also] : [];
  return (
    <li className="flex flex-wrap items-center gap-x-2 gap-y-1 leading-snug">
      {actors.map((a, i) => (
        <span key={a} className="inline-flex items-center gap-1.5">
          <UserToken username={a} size="sm" />
          <b className="font-lf-heading">{a}</b>
          {i < actors.length - 1 && ","}
        </span>
      ))}
      {!(log.type === "VISIT" && !log.target) && (
        <span className="font-lf-heading text-sm text-lf-rubric">{actors.length > 1 && log.type === "MAUL" ? t("verb.MAUL_MANY") : verbLabel[log.type]}</span>
      )}
      {targets.map((name, i) => (
        <span key={name} className="inline-flex items-center gap-1.5">
          <UserToken username={name} size="sm" />
          <b className="font-lf-heading">{name}{i < targets.length - 1 && log.type !== "SWAP" && ","}</b>
          {i < targets.length - 1 && log.type === "SWAP" && <i className="fas fa-exchange-alt" aria-hidden="true" />}
        </span>
      ))}
      {targets.length === 0 && (log.type === "VISIT" ? <span className="font-lf-heading text-sm text-lf-rubric">{t("game.log.staysHome")}</span> : log.type !== "SLEEP" && log.type !== "LAST_CHANCE" && <span className="font-lf-heading">{t("game.log.nobody")}</span>)}
      {log.blocked === true && <Badge variant="secondary">{t("game.log.blocked")}</Badge>}
      {log.seenWolf === true && <Badge variant="destructive">{t("game.log.wolf")}</Badge>}
      {log.seenWolf === false && <Badge variant="outline">{t("game.log.notWolf")}</Badge>}
      <LogOutcome entry={log} />
    </li>
  );
}
