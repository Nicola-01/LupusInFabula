import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Panel } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

/** Result of the last action you sent: deaths, the stake, checks, the winner. Dismissable. */
export function PlayOutcome({ result: r, onClose }: { result: S["PlayResponse"]; onClose: () => void }) {
  const { t } = useI18n();
  const { phaseLabel, subphaseLabel, winnerLabel } = useLabels();
  const list = (names: string[]) => names.join(", ");

  return (
    <Panel className="space-y-1 p-4 text-sm">
      <p className="font-lf-heading text-base font-bold">{t("game.result.title")}</p>
      <p>{t("game.result.now", { round: r.round, phase: phaseLabel[r.phase], subphase: subphaseLabel[r.subphase] })}</p>
      <p>{r.deaths.length > 0 ? t("game.result.deaths", { list: list(r.deaths) }) : t("game.result.noDeaths")}</p>
      {r.eliminated && <p>{t("game.result.eliminated", { name: r.eliminated })}</p>}
      {r.candidates.length > 0 && <p>{t("game.result.candidates", { list: list(r.candidates) })}</p>}
      {r.insights.map((i, k) => (
        <p key={`${r.round}-${r.subphase}-${i.player}-${i.target}-${k}`}>
          {t("game.result.insight", {
            player: i.player,
            target: i.target,
            verdict: t(i.wolf ? "game.verdict.wolf" : "game.verdict.notWolf"),
          })}
        </p>
      ))}
      {r.toldBlocked.length > 0 && <p>{t("game.result.blocked", { list: list(r.toldBlocked) })}</p>}
      {r.winner && <p>{t("game.result.winner", { winner: winnerLabel[r.winner] })}</p>}
      <Button size="sm" variant="ghost" onClick={onClose}>
        {t("common.close")}
      </Button>
    </Panel>
  );
}
