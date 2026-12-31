import { Button } from "@/components/ui/button";
import { Popover, PopoverContent, PopoverTitle, PopoverTrigger } from "@/components/ui/popover";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import type { PlagueTarget } from "../play/playState";
import { PlagueMask } from "./PlagueMask";

/**
 * The plague mask of an anointed seat as a button: it opens the report (day). Progress in the popover (MASTER_FREE: a meter of the
 * reports needed), or the master's note when the master decides. Sits beside the token button, never inside it.
 */
export function PlagueReport({ username, target, sending, onReport, caught, table }: { username: string; target: PlagueTarget; sending: boolean; onReport: () => void; caught: boolean; table: string }) {
  const { t } = useI18n();
  const { reports, needed, mine } = target;
  const open = t("game.plague.open", { name: username });
  const label = needed !== null ? `${open}, ${t("game.plague.progress", { reports, needed })}` : open;
  return (
    <Popover>
      <PopoverTrigger asChild>
        <button type="button" className="tbl-plague-report" aria-label={label}>
          <PlagueMask username={username} table={table} caught={caught} />
          {reports > 0 && needed !== null && (
            <span className="tbl-plague-count" aria-hidden="true">
              {reports}/{needed}
            </span>
          )}
        </button>
      </PopoverTrigger>
      <PopoverContent className="flex w-60 flex-col gap-2">
        <PopoverTitle>{t("game.plague.title", { name: username })}</PopoverTitle>
        <p className="text-sm">{t("game.plague.ask")}</p>
        {needed !== null ? (
          <>
            <div className="flex gap-1" aria-hidden="true">
              {Array.from({ length: needed }, (_, i) => (
                <span key={i} className={cn("h-2 flex-1 rounded-full", i < reports ? "bg-lf-felt" : "bg-lf-ink2/20")} />
              ))}
            </div>
            <p className="text-sm">{t("game.plague.progress", { reports, needed })}</p>
          </>
        ) : (
          <p className="text-sm">{t("game.plague.master")}</p>
        )}
        <Button className="w-full" disabled={sending || mine} onClick={onReport}>
          {t(mine ? "game.plague.reported" : needed === null ? "game.plague.kill" : "game.plague.report")}
        </Button>
      </PopoverContent>
    </Popover>
  );
}
