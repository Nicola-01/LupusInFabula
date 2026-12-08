import type { RoleName } from "@/api/types";
import { RoleIcon, FACTIONS } from "@/components/lupus";
import { useRoles } from "@/lib/useRoles";
import { plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

/** The deck of the game: each role with its count, on its faction colour. */
export function DeckPanel({ deck }: { deck: Record<string, number> }) {
  const roles = useRoles();
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  const entries = Object.entries(deck);
  const total = entries.reduce((sum, [, n]) => sum + n, 0);

  return (
    <div className="flex flex-col gap-3">
      <ul className="flex flex-col gap-2">
        {entries.map(([name, n]) => {
          const r = name as RoleName;
          const type = roles?.get(r)?.type;
          const color = type ? FACTIONS[type]?.color : undefined;
          return (
            <li
              key={name}
              className="flex items-center gap-3 rounded-sm border border-lf-brass border-l-[6px] bg-lf-paper px-3 py-2 text-lf-ink"
              style={color ? { borderLeftColor: color } : undefined}
            >
              <RoleIcon role={r} className="w-5 text-center" />
              <span className="min-w-0 flex-1 font-bold">{roleLabel(r)}</span>
              <span className="font-lf-heading">× {n}</span>
            </li>
          );
        })}
      </ul>
      <p className="text-lf-ink2">{plural(t, "game.deck.cards", total)}</p>
    </div>
  );
}
