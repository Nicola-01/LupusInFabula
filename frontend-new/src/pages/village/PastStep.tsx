import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { playersAt, stepArrows, stepCounts, tablePhase, type ReplayStep } from "@/pages/replay/buildReplay";
import { GameTable } from "./table/GameTable";
import { LogLine } from "./LogTable";
import { logKey } from "./logKey";

/** Read-only view of one past step: the table and the step's lines. */
export function PastStep({ steps, at, players, me }: { steps: ReplayStep[]; at: number; players: S["GamePlayerResponse"][]; me?: string }) {
  const { t } = useI18n();
  const { subphaseLabel, stepTitle } = useLabels();
  const step = steps[at];
  const seats = [...playersAt(players, steps, at)].sort((a, b) => a.seat - b.seat).map((p) => ({ username: p.username, dead: p.dead, role: p.role }));
  return (
    <div className="flex flex-col gap-4">
      <header>
        <h1 className="font-lf-title text-3xl leading-tight font-bold sm:text-4xl">{stepTitle(step.subphase, step.round)}</h1>
      </header>
      <GameTable seats={seats} phase={tablePhase(step.subphase)} title={t("game.round", { n: step.round })} subtitle={subphaseLabel[step.subphase]} me={me} arrows={stepArrows(step.logs)} counts={stepCounts(step.logs)} />
      {step.logs.length > 0 && (
        <ol className="flex list-none flex-col gap-3 p-0">
          {step.logs.map((log, j) => <LogLine key={logKey(log, j)} log={log} />)}
        </ol>
      )}
      <p className={step.deaths.length > 0 ? "font-bold text-lf-wax" : "text-lf-ink2"}>
        {step.deaths.length > 0 ? t("game.result.deaths", { list: step.deaths.join(", ") }) : t("game.replay.noDeaths")}
      </p>
    </div>
  );
}
