import { Check, X } from "lucide-react";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { S } from "@/api/types";
import { plural, useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import { countsFrom, sameCounts, totalOf, type Counts, type Role } from "./helpers";
import { SavePresetDialog } from "./SavePresetDialog";

type Props = {
  roles: Role[];
  decks: S["DeckResponse"][];
  counts: Counts;
  onApply: (counts: Counts) => void;
  onSave: (name: string, counts: Counts) => Promise<boolean>;
  onDelete: (id: string) => void;
};

/** The user's saved decks as one-tap presets. Applying copies the deck into the current counts. */
export function PresetBar({ roles, decks, counts, onApply, onSave, onDelete }: Props) {
  const { t } = useI18n();
  const [saveOpen, setSaveOpen] = useState(false);
  const total = totalOf(counts);

  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center justify-between gap-3">
        <h3 className="text-sm">{t("newGame.presets.title")}</h3>
        <Button type="button" variant="outline" className="h-11 px-3" onClick={() => setSaveOpen(true)} disabled={total === 0}>
          {t("newGame.presets.save")}
        </Button>
      </div>

      {decks.length === 0 ? (
        <p className="text-[15px] text-lf-ink2">{t("newGame.presets.empty")}</p>
      ) : (
        <div role="group" aria-label={t("newGame.presets.label")} className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1 sm:mx-0 sm:px-0">
          {decks.map((deck) => {
            const deckCounts = countsFrom(roles, deck.roles);
            const on = sameCounts(deckCounts, counts);
            return (
              <div
                key={deck.id}
                className={cn(
                  "flex shrink-0 items-center rounded-full border-2",
                  on ? "border-lf-felt bg-lf-felt text-lf-on-felt" : "border-lf-brass bg-lf-paper text-lf-ink",
                )}
              >
                <button
                  type="button"
                  aria-pressed={on}
                  onClick={() => onApply(deckCounts)}
                  className="flex min-h-11 items-center gap-2 px-4 text-sm font-bold"
                >
                  {on && <Check className="size-4" aria-hidden="true" />}
                  {deck.name}
                  <span className="font-normal opacity-80">· {plural(t, "newGame.card", totalOf(deck.roles))}</span>
                </button>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  aria-label={t("newGame.presets.delete", { name: deck.name })}
                  onClick={() => onDelete(deck.id)}
                  className="mr-0.5 size-11 rounded-full"
                >
                  <X />
                </Button>
              </div>
            );
          })}
        </div>
      )}

      <SavePresetDialog
        open={saveOpen}
        total={total}
        onOpenChange={setSaveOpen}
        onSave={(name) => onSave(name, counts)}
      />
    </div>
  );
}
