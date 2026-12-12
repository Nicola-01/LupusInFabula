import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { countsFrom, sameCounts, totalOf, type Counts, type Role } from "./helpers";
import { DeckTile } from "./DeckTile";
import { SavePresetDialog } from "./SavePresetDialog";

type Props = {
  roles: Role[];
  decks: S["DeckResponse"][];
  counts: Counts;
  onApply: (counts: Counts) => void;
  onSave: (name: string, counts: Counts) => Promise<boolean>;
};

/** The user's saved decks as one-tap preset tiles showing their cards. Applying copies the deck into the current counts. */
export function PresetBar({ roles, decks, counts, onApply, onSave }: Props) {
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
        <div role="group" aria-label={t("newGame.presets.label")} className="lf-scroll -mx-4 flex gap-2 overflow-x-auto px-4 py-2 sm:mx-0 sm:px-0">
          {decks.map((deck) => {
            const deckCounts = countsFrom(roles, deck.roles);
            return (
              <DeckTile
                key={deck.id}
                deck={deck}
                on={sameCounts(deckCounts, counts)}
                onApply={() => onApply(deckCounts)}
              />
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
