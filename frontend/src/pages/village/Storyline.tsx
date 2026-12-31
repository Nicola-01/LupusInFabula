import { useEffect, useRef } from "react";
import { ChevronLeft, ChevronRight, SkipForward } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import type { ReplayStep } from "@/pages/replay/buildReplay";

/** "phase" (night, day vote start): a diamond. "sub" (later subphases): a small dot. "now" (last stop, game running): a triangle, the "you are here" mark; at the end the last stop is a diamond. Filled when shown. Fixed h-4 box, so the line runs through every marker. */
function Marker({ kind, active }: { kind: "phase" | "sub" | "now"; active: boolean }) {
  return (
    <span className="flex h-4 items-center justify-center" aria-hidden="true">
      <span
        className={cn(
          kind !== "now" && "border-2 bg-lf-paper",
          kind === "phase" && "size-3 rotate-45 rounded-[2px] border-lf-brass",
          kind === "sub" && "size-2.5 rounded-full border-lf-brass",
          kind === "now" && "size-3 border-0 bg-lf-rubric/60 [clip-path:polygon(15%_0,100%_50%,15%_100%)]",
          active && (kind === "now" ? "bg-lf-rubric" : "bg-lf-brass"),
        )}
      />
    </span>
  );
}

const isPhaseStart = (s: ReplayStep["subphase"]) => s === "NIGHT" || s === "VOTE";

/** Past steps of the game as a row of stops, plus "Now". `at` = index of the step shown, null = now. */
export function Storyline({
  steps,
  at,
  onSelect,
  nowLabel,
  now,
}: {
  steps: ReplayStep[];
  at: number | null;
  onSelect: (at: number | null) => void;
  nowLabel?: string;
  now: { phase: "NIGHT" | "DAY"; round: number };
}) {
  const { t } = useI18n();
  const { subphaseLabel } = useLabels();
  const list = useRef<HTMLOListElement>(null);
  // phones: the row scrolls, keep the shown stop in view when the arrows move it
  useEffect(() => {
    list.current?.querySelector('[aria-current="step"]')?.scrollIntoView({ behavior: "smooth", block: "nearest", inline: "center" });
  }, [at]);
  const last = steps.length - 1;
  const current = at ?? steps.length; // "now" is one past the last step
  const ended = nowLabel !== undefined; // the caller passes nowLabel only when the game is over
  // connector after stop i: filled up to the shown stop, faint after it
  const track = (filled: boolean) =>
    cn(
      "after:absolute after:left-1/2 after:top-[10px] after:-z-10 after:h-1 after:rounded-full after:transition-colors after:duration-500 motion-reduce:after:transition-none",
      filled ? "after:bg-lf-brass" : "after:bg-lf-brass/25",
    );
  // BALLOT_1/BALLOT_2/EXTRA keep their subphase name; night and vote stops are named by round
  const stopLabel = (s: ReplayStep) =>
    s.subphase === "NIGHT"
      ? t("game.title.night", { round: s.round })
      : s.subphase === "VOTE"
        ? t("game.story.day", { round: s.round })
        : subphaseLabel[s.subphase];
  const go = (i: number) => onSelect(i > last ? null : Math.max(0, i));
  const nowText = now.phase === "NIGHT" ? t("game.title.night", { round: now.round }) : t("game.story.day", { round: now.round });
  const stop = (active: boolean) =>
    cn(
      "flex w-full flex-col items-center gap-1 rounded-md px-2 py-1 text-xs whitespace-nowrap text-lf-ink2 hover:text-lf-ink focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-lf-focus",
      active && "font-bold text-lf-ink",
    );
  return (
    <nav aria-label={t("game.story.label")} className="flex items-center gap-2">
      {/* balances the second button on the right, so the row is centred on the page column */}
      <span aria-hidden="true" className="hidden size-9 shrink-0 sm:block" />
      <Button variant="ghost" size="icon" aria-label={t("game.story.previous")} disabled={current === 0} onClick={() => go(current - 1)} className="active:not-aria-[haspopup]:translate-y-0">
        <ChevronLeft />
      </Button>
      <ol ref={list} className="relative flex min-w-0 flex-1 items-start justify-center-safe gap-0 overflow-x-auto pt-1 pb-2 [scrollbar-width:thin] [scrollbar-color:color-mix(in_oklab,var(--lf-brass)_70%,transparent)_transparent]">
        {steps.map((s, i) => (
          <li key={`${s.round}-${s.subphase}`} className={cn("relative isolate flex min-w-[4.5rem] max-w-32 flex-1 basis-0 flex-col items-center after:-right-1/2", track(i < current))}>
            <button type="button" aria-current={i === at ? "step" : undefined} onClick={() => onSelect(i)} className={stop(i === at)}>
              <Marker kind={isPhaseStart(s.subphase) ? "phase" : "sub"} active={i === at} />
              <span>{stopLabel(s)}</span>
            </button>
          </li>
        ))}
        {/* the future, after "now": a dashed line */}
        <li className={cn("relative isolate flex min-w-[4.5rem] max-w-32 flex-1 basis-0 flex-col items-center", !ended && "after:absolute after:left-1/2 after:-right-6 after:top-[10px] after:-z-10 after:h-1 after:bg-[repeating-linear-gradient(90deg,var(--lf-brass)_0_6px,transparent_6px_11px)] after:opacity-60")}>
          <button type="button" aria-label={`${nowLabel ?? t("game.story.now")}, ${nowText}`} aria-current={at === null ? "step" : undefined} onClick={() => onSelect(null)} className={stop(at === null)}>
            <Marker kind={ended ? "phase" : "now"} active={at === null} />
            {nowLabel && <span>{nowLabel}</span>}
            <span>{nowText}</span>
          </button>
        </li>
      </ol>
      <Button variant="ghost" size="icon" aria-label={t("game.story.next")} disabled={at === null} onClick={() => go(current + 1)} className="active:not-aria-[haspopup]:translate-y-0">
        <ChevronRight />
      </Button>
      <Button variant="ghost" size="icon" aria-label={t("game.story.backToNow")} title={t("game.story.backToNow")} disabled={at === null} onClick={() => onSelect(null)} className="active:not-aria-[haspopup]:translate-y-0">
        <SkipForward />
      </Button>
    </nav>
  );
}
