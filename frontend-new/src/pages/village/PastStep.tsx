import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { UserToken } from "@/components/lupus";
import { ballotCandidates, playersAt, stepArrows, stepCounts, tablePhase, type ReplayStep } from "@/pages/replay/buildReplay";
import { GameTable } from "./table/GameTable";
import { LogLine } from "./LogTable";
import { groupVotes, logKey } from "./logKey";

/** Read-only view of one past step: the table and the step's lines. */
export function PastStep({ steps, at, players, me }: { steps: ReplayStep[]; at: number; players: S["GamePlayerResponse"][]; me?: string }) {
  const { t } = useI18n();
  const { subphaseLabel, stepTitle } = useLabels();
  const step = steps[at];
  const focus =
    step.subphase === "VOTE" ? ballotCandidates(stepCounts(step.logs))
    : step.subphase === "BALLOT_1" ? ballotCandidates(stepCounts(step.logs), 1)
    : step.subphase === "EXTRA" ? step.deaths
    : undefined;
  const seats = [...playersAt(players, steps, at)].sort((a, b) => a.seat - b.seat).map((p) => ({ username: p.username, dead: p.dead, role: p.role }));
  return (
    <div className="flex flex-col gap-4">
      <header>
        <h1 className="font-lf-title text-3xl leading-tight font-bold sm:text-4xl">{stepTitle(step.subphase, step.round)}</h1>
      </header>
      <GameTable seats={seats} phase={tablePhase(step.subphase)} title={t("game.round", { n: step.round })} subtitle={subphaseLabel[step.subphase]} me={me} arrows={stepArrows(step.logs)} counts={stepCounts(step.logs)} focus={focus} />
      {step.logs.length > 0 && (
        <ol className="flex list-none flex-col gap-2 p-0">
          {groupVotes(step.logs).map(({ log, actors }, j) => <LogLine key={logKey(log, j)} log={log} actors={actors} />)}
        </ol>
      )}
      {step.deaths.length > 0 ? (
        <ul className="flex list-none flex-col gap-2 border-t border-lf-brass/40 p-0 pt-3">
          {step.deaths.map((name) => (
            <li key={name} className="flex items-center gap-2">
              <i className="fas fa-skull text-lf-wax" aria-hidden="true" />
              <span className="inline-flex items-center gap-1.5 grayscale">
                <UserToken username={name} size="sm" />
                <b className="font-lf-heading line-through decoration-lf-wax">{name}</b>
              </span>
              <span className="font-lf-heading text-sm text-lf-wax">{t("game.players.dead")}</span>
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-lf-ink2">{t("game.replay.noDeaths")}</p>
      )}
    </div>
  );
}
