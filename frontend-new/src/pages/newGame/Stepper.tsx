import { Check } from "lucide-react";
import { STEPS } from "./helpers";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";

/** Four steps on top of the page; `current` is 0-based. Done steps get a check mark. */
export function Stepper({ current }: { current: number }) {
  const { t } = useI18n();
  return (
    <ol aria-label={t("newGame.stepper.label")} className="flex items-start">
      {STEPS.map((step, i) => {
        const state = i < current ? "done" : i === current ? "current" : "todo";
        return (
          <li key={step.key} aria-current={state === "current" ? "step" : undefined} className="relative flex flex-1 flex-col items-center gap-1">
            {i > 0 && (
              <span aria-hidden="true" className={cn("absolute top-[15px] right-1/2 z-0 h-0.5 w-full", i <= current ? "bg-lf-brass" : "bg-[rgba(176,138,46,.35)]")} />
            )}
            <span
              className={cn(
                "relative z-10 flex size-8 items-center justify-center rounded-full border-2 text-sm font-bold",
                state === "done" && "border-lf-brass bg-lf-brass text-lf-seal-warn-text",
                state === "current" && "border-lf-felt bg-lf-felt text-lf-on-felt shadow-[0_0_0_3px_var(--lf-hl)]",
                state === "todo" && "border-lf-brass bg-lf-paper text-lf-ink2",
              )}
            >
              {state === "done" ? <Check className="size-4" aria-hidden="true" /> : i + 1}
              <span className="sr-only">{state === "done" ? t("newGame.stepper.done") : state === "current" ? t("newGame.stepper.current") : ""}</span>
            </span>
            <span className={cn("font-lf-heading text-xs sm:text-sm", state === "current" ? "font-bold text-lf-ink" : "text-lf-ink2")}>
              {t(step.title)}
            </span>
          </li>
        );
      })}
    </ol>
  );
}
