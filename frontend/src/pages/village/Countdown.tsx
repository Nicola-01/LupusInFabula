import NumberFlow, { NumberFlowGroup } from "@number-flow/react";
import { useNow } from "@/lib/useNow";
import { useI18n } from "@/i18n";

/** mm:ss left until `deadline` (ISO date-time), "Time's up" once it has passed. */
export function Countdown({ deadline }: { deadline: string }) {
  const { t } = useI18n();
  const now = useNow();
  const remaining = Date.parse(deadline) - now;
  if (remaining <= 0) return <div className="font-lf-title text-2xl">{t("game.timeUp")}</div>;

  const totalSeconds = Math.floor(remaining / 1000);
  const two = { minimumIntegerDigits: 2 } as const;
  return (
    <div className="font-lf-title text-2xl tabular-nums" role="timer" aria-label={`${String(Math.floor(totalSeconds / 60)).padStart(2, "0")}:${String(totalSeconds % 60).padStart(2, "0")}`}>
      <NumberFlowGroup>
        <NumberFlow value={Math.floor(totalSeconds / 60)} format={two} trend={-1} />
        <NumberFlow value={totalSeconds % 60} format={two} trend={-1} prefix=":" digits={{ 1: { max: 5 } }} />
      </NumberFlowGroup>
    </div>
  );
}
