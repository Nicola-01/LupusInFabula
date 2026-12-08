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
  onBack: () => void;
  onNext: () => void;
  onCreate: () => void;
};

/** Sticky bottom bar (thumb zone): status, the deck tray on the roles step, then Back / Next or Create. */
export function BottomBar({ stepIndex, lastIndex, players, roles, counts, submitting, onBack, onNext, onCreate }: Props) {
  const { t } = useI18n();
  const inDeck = roles.filter((r) => (counts[r.name] ?? 0) > 0);
  const isRoles = stepIndex === 1;

  return (
    <div className="sticky bottom-0 z-30 -mx-4 mt-2 border-t-[3px] border-double border-lf-brass bg-lf-paper px-4 pt-3 pb-4 shadow-[0_-4px_12px_rgba(60,40,20,.18)]">
      <div className="mx-auto flex max-w-[760px] flex-col gap-3">
        <p aria-live="polite" className="text-center text-sm font-bold">
          {t("newGame.counts", { players: plural(t, "newGame.player", players), cards: plural(t, "newGame.card", totalOf(counts)) })}
        </p>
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
        <div className="flex gap-3">
          <Button type="button" variant="outline" className="h-11 flex-1 gap-2" onClick={onBack} disabled={stepIndex === 0}>
            <ArrowLeft aria-hidden="true" /> {t("newGame.back")}
          </Button>
          {stepIndex < lastIndex ? (
            <Button type="button" className="h-11 flex-[2] gap-2" onClick={onNext}>
              {t("newGame.next")} <ArrowRight aria-hidden="true" />
            </Button>
          ) : (
            <Button type="button" className="h-11 flex-[2]" onClick={onCreate} disabled={submitting}>
              {t("newGame.create")}
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
