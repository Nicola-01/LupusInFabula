import { Check } from "lucide-react";
import { STEPS } from "./helpers";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";

const ICONS: Record<(typeof STEPS)[number]["key"], string> = { players: "fa-users", roles: "fa-theater-masks", options: "fa-cog", summary: "fa-scroll" };

/**
 * Four steps on top of the page; `current` is 0-based, `reached` is the furthest step visited so far (>= current).
 * Done and already-visited steps are clickable (`onSelect`); visited steps ahead of the current one are dashed.
 */
export function Stepper({ current, reached, onSelect }: { current: number; reached: number; onSelect: (i: number) => void }) {
  const { t } = useI18n();
  return (
    <ol aria-label={t("newGame.stepper.label")} className="flex items-start">
      {STEPS.map((step, i) => {
        const state = i === current ? "current" : i < current ? "done" : i <= reached ? "visited" : "todo";
        const clickable = state === "done" || state === "visited";
        const inner = (
          <>
            <span
              className={cn(
                "relative z-10 flex size-8 items-center justify-center rounded-full border-2 text-sm font-bold",
                state === "done" && "border-lf-brass bg-lf-brass text-lf-seal-warn-text",
                state === "current" && "border-lf-felt bg-lf-felt text-lf-on-felt shadow-[0_0_0_3px_var(--lf-hl)]",
                state === "todo" && "border-lf-brass bg-lf-paper text-lf-ink2",
                state === "visited" && "border-dashed border-lf-brass bg-lf-paper text-lf-ink",
              )}
            >
              {state === "done" ? <Check className="size-4" aria-hidden="true" /> : <i className={cn("fas text-[13px]", ICONS[step.key])} aria-hidden="true" />}
              <span className="sr-only">{i + 1}. </span>
              <span className="sr-only">{state === "done" ? t("newGame.stepper.done") : state === "current" ? t("newGame.stepper.current") : ""}</span>
            </span>
            <span className={cn("font-lf-heading text-xs sm:text-sm", state === "current" ? "font-bold text-lf-ink" : "text-lf-ink2")}>
              {t(step.title)}
            </span>
          </>
        );
        return (
          <li key={step.key} aria-current={state === "current" ? "step" : undefined} className="relative flex flex-1 flex-col items-center gap-1">
            {i > 0 && (
              <span
                aria-hidden="true"
                className={cn(
                  "absolute top-[15px] right-1/2 z-0 w-full",
                  i <= current && "h-0.5 bg-lf-brass",
                  i > current && i <= reached && "h-0 border-t-2 border-dashed border-lf-brass",
                  i > reached && "h-0.5 bg-[rgba(176,138,46,.35)]",
                )}
              />
            )}
            {clickable ? (
              <button
                type="button"
                onClick={() => onSelect(i)}
                className="relative z-10 flex flex-col items-center gap-1 rounded-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lf-brass [&>span:first-child]:hover:brightness-110 cursor-pointer"
              >
                {inner}
              </button>
            ) : (
              <div aria-disabled={state === "todo" || undefined} className={cn("relative z-10 flex flex-col items-center gap-1", state === "todo" && "cursor-not-allowed")}>{inner}</div>
            )}
          </li>
        );
      })}
    </ol>
  );
}
