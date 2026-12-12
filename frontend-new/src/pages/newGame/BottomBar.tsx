import { ArrowLeft, ArrowRight } from "lucide-react";
import { Button } from "@/components/ui/button";
import { RoleCard } from "@/components/lupus";
import { plural, useI18n } from "@/i18n";
import { totalOf, type Counts, type Role } from "./helpers";

type Props = {
  stepIndex: number;
  lastIndex: number;
  players: number;
  roles: Role[];
  counts: Counts;
  submitting: boolean;
  /** Why the wizard can't go on (null = ok). */
  block: string | null;
  onBack: () => void;
  onNext: () => void;
  onCreate: () => void;
};

/** Sticky bottom bar (thumb zone): status, the deck tray on the roles step, then Back / Next or Create. */
export function BottomBar({ stepIndex, lastIndex, players, roles, counts, submitting, block, onBack, onNext, onCreate }: Props) {
  const { t } = useI18n();
  const inDeck = roles.filter((r) => (counts[r.name] ?? 0) > 0);
  const isRoles = stepIndex === 1;

  return (
    <div className="fixed inset-x-0 bottom-0 z-30 border-t-[3px] border-double border-lf-brass bg-lf-paper px-4 py-2 pb-[max(0.5rem,env(safe-area-inset-bottom))] shadow-[0_-4px_12px_rgba(60,40,20,.18)]">
      <div className="mx-auto flex max-w-[760px] flex-col gap-2">
        {isRoles && (
          <ul aria-label={t("newGame.deck.label")} className="flex items-center overflow-x-auto px-1 py-1">
            {inDeck.length === 0 && <li className="text-sm text-lf-ink2">{t("newGame.deck.empty")}</li>}
            {inDeck.map((r) => (
              <li key={r.name} className="relative -ml-3 w-9 shrink-0 first:ml-0">
                <RoleCard role={r.name} size="sm" className="w-full" />
                <span className="absolute -top-1 -right-1 rounded-full bg-lf-brass px-1 text-[10px] leading-4 font-bold text-[#1f160f]" aria-hidden="true">
                  ×{counts[r.name]}
                </span>
              </li>
            ))}
          </ul>
        )}
        <div className="flex h-9 items-center gap-3">
          <Button type="button" variant="outline" size="sm" className="h-9 gap-1.5 px-3" onClick={onBack} disabled={stepIndex === 0}>
            <ArrowLeft aria-hidden="true" /> {t("newGame.back")}
          </Button>
          <p aria-live="polite" className="min-w-0 flex-1 text-center text-sm font-bold" title={block ?? undefined}>
            {block ? (
              <span className="inline-flex items-center gap-1.5 text-lf-rubric">
                <i className="fas fa-exclamation-circle shrink-0" aria-hidden="true" />
                <span className="line-clamp-2 text-xs leading-tight sm:text-sm">{block}</span>
              </span>
            ) : (
              t("newGame.counts", { players: plural(t, "newGame.player", players), cards: plural(t, "newGame.card", totalOf(counts)) })
            )}
          </p>
          {stepIndex < lastIndex ? (
            <Button type="button" size="sm" className="h-9 gap-1.5 px-4" onClick={onNext} disabled={!!block}>
              {t("newGame.next")} <ArrowRight aria-hidden="true" />
            </Button>
          ) : (
            <Button type="button" size="sm" className="h-9 px-4" onClick={onCreate} disabled={submitting || !!block}>
              {t("newGame.create")}
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
