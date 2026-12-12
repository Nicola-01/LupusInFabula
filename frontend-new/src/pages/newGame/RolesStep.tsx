import type { Dispatch, SetStateAction } from "react";
import { Eraser } from "lucide-react";
import type { S } from "@/api/types";
import { plural, useI18n } from "@/i18n";
import { totalOf, type Counts, type Role } from "./helpers";
import { PresetBar } from "./PresetBar";
import { RoleGroups } from "./RoleGroups";

type Props = {
  roles: Role[];
  decks: S["DeckResponse"][];
  counts: Counts;
  setCounts: Dispatch<SetStateAction<Counts>>;
  players: number;
  onSaveDeck: (name: string, counts: Counts) => Promise<boolean>;
};

/** Deck builder: presets on top, then roles grouped by faction in collapsible sections (all open by default). Only the card and player totals, no balance rules. */
export function RolesStep({ roles, decks, counts, setCounts, players, onSaveDeck }: Props) {
  const { t } = useI18n();
  const total = totalOf(counts);

  return (
    <div className="flex flex-col gap-6">
      <div className="flex items-center justify-between gap-3">
        <p role="status" className="font-lf-heading text-base font-bold">
          {t("newGame.roles.status", { cards: plural(t, "newGame.card", total), players: plural(t, "newGame.player", players) })}
        </p>
        {total > 0 && (
          <button
            type="button"
            className="inline-flex items-center gap-1.5 text-sm font-bold text-lf-rubric underline-offset-2 hover:underline"
            onClick={() => setCounts({})}
          >
            <Eraser aria-hidden="true" className="size-4" />
            {t("newGame.roles.clear")}
          </button>
        )}
      </div>

      <PresetBar
        roles={roles}
        decks={decks}
        counts={counts}
        onApply={setCounts}
        onSave={onSaveDeck}
      />

      <RoleGroups roles={roles} counts={counts} setCounts={setCounts} />
    </div>
  );
}
