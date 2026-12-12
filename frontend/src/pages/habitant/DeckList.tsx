import { Layers, Plus } from "lucide-react";
import type { S } from "@/api/types";
import { Panel } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { DeckTile } from "@/pages/newGame/DeckTile";

export function DeckList({
  decks,
  onDelete,
  onEdit,
  onCopy,
  onNew,
}: {
  decks: S["DeckResponse"][];
  onDelete?: (id: string) => void;
  onEdit?: (deck: S["DeckResponse"]) => void;
  onCopy?: (deck: S["DeckResponse"]) => void;
  onNew?: () => void;
}) {
  const { t } = useI18n();
  if (decks.length === 0 && !onNew) {
    return (
      <Panel className="flex flex-col items-center gap-3 px-6 py-12 text-center">
        <Layers className="size-10 text-lf-brass" aria-hidden="true" />
        <p className="font-lf-heading text-lg font-semibold">{t("habitant.decks.empty")}</p>
      </Panel>
    );
  }

  // flex on each li: the tile stretches to the tallest tile of its row
  return (
    <ul className="flex flex-wrap gap-3">
      {decks.map((d) => (
        <li key={d.id} className="flex">
          <DeckTile deck={d} onDelete={onDelete ? () => onDelete(d.id) : undefined} onEdit={onEdit ? () => onEdit(d) : undefined} onCopy={onCopy ? () => onCopy(d) : undefined} />
        </li>
      ))}
      {onNew && (
        <li className="flex">
          <button
            type="button"
            onClick={onNew}
            aria-label={t("habitant.decks.new")}
            title={t("habitant.decks.new")}
            className="flex min-h-44 w-60 items-center justify-center rounded-lg border-2 border-dashed border-lf-brass/70 text-lf-brass transition-colors hover:border-lf-brass hover:bg-lf-hl"
          >
            <Plus className="size-10" aria-hidden="true" />
          </button>
        </li>
      )}
    </ul>
  );
}
