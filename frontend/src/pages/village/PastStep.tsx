import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { Panel, UserToken } from "@/components/lupus";
import { cn } from "@/lib/utils";
import { ballotCandidates, newlyAnointed, plagueVictims, playersAt, stepArrows, stepCounts, tablePhase, type ReplayStep } from "@/pages/replay/buildReplay";
import { GameTable } from "./table/GameTable";
import { LogLine, VoteTally } from "./LogTable";
import { groupVotes, logKey } from "./logKey";

/**
 * Read-only view of one past step: the table and the step's lines.
 * `covered`: the viewer's card is face down, so the roles are hidden; a night step then shows no arrows and no lines (the deaths and the votes stay public).
 */
export function PastStep({ steps, at, players, me, covered = false }: { steps: ReplayStep[]; at: number; players: S["GamePlayerResponse"][]; me?: string; covered?: boolean }) {
  const { t } = useI18n();
  const { subphaseLabel, stepTitle } = useLabels();
  const step = steps[at];
  const hiddenNight = covered && step.subphase === "NIGHT";
  const skipped = step.subphase === "VOTE" && step.logs.length === 0 && step.deaths.length === 0;
  const focus =
    skipped ? undefined
    : step.subphase === "VOTE" ? ballotCandidates(stepCounts(step.logs))
    : step.subphase === "BALLOT_1" ? ballotCandidates(stepCounts(step.logs), 1)
    : step.subphase === "EXTRA" ? step.deaths
    : undefined;
  const grouped = groupVotes(step.logs);
  const votes = grouped.flatMap(({ log, actors }) => (log.type === "VOTE" && log.target ? [{ target: log.target, voters: actors }] : []));
  // plague rows are told by the deaths and the anointed list below, not by the lines
  const rest = grouped.filter(({ log, actors }) => !(log.type === "VOTE" && log.target) && !(log.type === "PLAGUE" && (log.phase === "DAY" || actors.length === 0)));
  const plagued = plagueVictims(step.logs);
  // a seat that died of the plague in any step (not only this one): its token is the plague mask
  const allVictims = plagueVictims(steps.flatMap((s) => s.logs));
  const anointedNow = newlyAnointed(players, steps, at);
  // the outcome is set off from the lines above it only when there are lines
  const linesShown = !hiddenNight && (votes.length > 0 || rest.length > 0);
  const seats = [...playersAt(players, steps, at)].sort((a, b) => a.seat - b.seat).map((p) => ({ username: p.username, dead: p.dead, role: covered ? null : p.role, anointed: p.anointed, plagued: p.dead && allVictims.has(p.username) }));
  return (
    <div className="flex flex-col gap-4">
      <header>
        <h1 className="font-lf-title text-3xl leading-tight font-bold sm:text-4xl">{stepTitle(step.subphase, step.round)}</h1>
      </header>
      <GameTable seats={seats} covered={covered} phase={tablePhase(step.subphase)} title={t("game.round", { n: step.round })} subtitle={subphaseLabel[step.subphase]} me={me} arrows={hiddenNight ? [] : stepArrows(step.logs)} counts={stepCounts(step.logs)} focus={focus} />
      <Panel className="mx-auto flex w-full max-w-lg flex-col gap-3 p-4">
        {!hiddenNight && votes.length > 0 && <VoteTally votes={votes} />}
        {!hiddenNight && rest.length > 0 && (
          <ol className="flex list-none flex-col gap-2 p-0">
            {rest.map(({ log, actors }, j) => <LogLine key={logKey(log, j)} log={log} actors={actors} />)}
          </ol>
        )}
        {step.deaths.length > 0 ? (
          <ul className={cn("flex list-none flex-col gap-2 p-0", linesShown && "border-t border-lf-brass/40 pt-3")}>
            {step.deaths.map((name) => (
              <li key={name} className="flex items-center gap-2">
                <i className="fas fa-skull text-lf-wax" aria-hidden="true" />
                <span className="inline-flex items-center gap-1.5 grayscale">
                  <UserToken username={name} size="sm" />
                  <b className="font-lf-heading line-through decoration-lf-wax">{name}</b>
                </span>
                <span className="font-lf-heading text-sm text-lf-wax">{t(plagued.has(name) ? "game.log.plagued" : "game.players.dead")}</span>
              </li>
            ))}
          </ul>
        ) : (
          <p className={cn("text-lf-ink2", linesShown && "border-t border-lf-brass/40 pt-3")}>{t(skipped ? "game.replay.daySkipped" : "game.replay.noDeaths")}</p>
        )}
        {anointedNow.length > 0 && (
          <ul className="flex list-none flex-col gap-2 border-t border-lf-brass/40 p-0 pt-3">
            {anointedNow.map((name) => (
              <li key={name} className="flex items-center gap-2">
                <i className="fas fa-biohazard text-lf-felt" aria-hidden="true" />
                <span className="inline-flex items-center gap-1.5">
                  <UserToken username={name} size="sm" />
                  <b className="font-lf-heading">{name}</b>
                </span>
                <span className="font-lf-heading text-sm text-lf-ink2">{t("game.log.anointed")}</span>
              </li>
            ))}
          </ul>
        )}
      </Panel>
    </div>
  );
}
