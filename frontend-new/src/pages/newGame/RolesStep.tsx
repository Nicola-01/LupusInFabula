import { useState, type Dispatch, type SetStateAction } from "react";
import type { RoleType, S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { factionOf, FACTIONS } from "@/components/lupus";
import { plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { addOne, removeOne, totalOf, type Counts, type Role } from "./helpers";
import { PresetBar } from "./PresetBar";
import { RoleInfoDialog } from "./RoleInfoDialog";
import { RoleTile } from "./RoleTile";

type Filter = RoleType | "ALL";

type Props = {
  roles: Role[];
  decks: S["DeckResponse"][];
  counts: Counts;
  setCounts: Dispatch<SetStateAction<Counts>>;
  players: number;
  onSaveDeck: (name: string, counts: Counts) => Promise<boolean>;
  onDeleteDeck: (id: string) => void;
};

/** Deck builder: presets on top, faction filter, then one tile per role. Only the card and player totals, no balance rules. */
export function RolesStep({ roles, decks, counts, setCounts, players, onSaveDeck, onDeleteDeck }: Props) {
  const { t } = useI18n();
  const { factionLabel } = useLabels();
  const [filter, setFilter] = useState<Filter>("ALL");
  const [info, setInfo] = useState<Role | null>(null);
  const total = totalOf(counts);
  const filters: { key: Filter; label: string }[] = [
    { key: "ALL", label: t("newGame.filter.all") },
    ...(Object.keys(FACTIONS) as RoleType[]).map((key) => ({ key, label: factionLabel[key] })),
  ];
  const visible = roles.filter((r) => filter === "ALL" || r.type === filter);

  const add = (role: Role) => setCounts((c) => addOne(c, role));
  const remove = (role: Role) => setCounts((c) => removeOne(c, role));

  return (
    <div className="flex flex-col gap-6">
      <p role="status" className="font-lf-heading text-base font-bold">
        {t("newGame.roles.status", { cards: plural(t, "newGame.card", total), players: plural(t, "newGame.player", players) })}
      </p>

      <PresetBar
        roles={roles}
        decks={decks}
        counts={counts}
        onApply={setCounts}
        onSave={onSaveDeck}
        onDelete={onDeleteDeck}
      />

      <div className="flex flex-col gap-3">
        <div role="group" aria-label={t("newGame.filter.label")} className="flex flex-wrap gap-2">
          {filters.map((f) => {
            const active = filter === f.key;
            return (
              <Button
                key={f.key}
                type="button"
                variant="outline"
                aria-pressed={active}
                onClick={() => setFilter(f.key)}
                className={cn(
                  "min-h-11 rounded-full border-2 px-3.5 text-sm font-bold",
                  active ? "border-lf-felt bg-lf-felt text-lf-on-felt hover:bg-lf-felt-hover" : "border-lf-brass bg-lf-paper text-lf-ink",
                )}
              >
                {f.key !== "ALL" && (
                  <span className="size-3 rounded-full border border-black/30" style={{ background: factionOf(f.key).color }} aria-hidden="true" />
                )}
                {f.label}
              </Button>
            );
          })}
        </div>

        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
          {visible.map((role) => (
            <RoleTile key={role.name} role={role} count={counts[role.name] ?? 0} onAdd={add} onRemove={remove} onInfo={setInfo} />
          ))}
        </div>
      </div>

      <RoleInfoDialog
        role={info}
        count={info ? (counts[info.name] ?? 0) : 0}
        onClose={() => setInfo(null)}
        onAdd={add}
      />
    </div>
  );
}
