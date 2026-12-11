import type { RoleName } from "@/api/types";
import { RoleCard } from "@/components/lupus";
import { useLabels } from "@/lib/labels";

/** The deck of the game: one small card per role with its count. */
export function DeckPanel({ deck }: { deck: Record<string, number> }) {
  const { roleLabel } = useLabels();

  return (
    <ul className="flex flex-wrap gap-3">
      {Object.entries(deck).map(([name, n]) => {
        const r = name as RoleName;
        return (
          <li key={name} className="flex w-[4.5rem] flex-col items-center gap-1 text-center">
            <span className="relative">
              <RoleCard role={r} size="sm" decorative />
              <span
                aria-hidden="true"
                className="absolute -top-2 -right-2 rounded-full border-2 border-lf-brass bg-lf-brass px-1 text-[11px] font-bold text-[#1f160f]"
              >
                ×{n}
              </span>
            </span>
            <span className="w-full truncate text-xs">{roleLabel(r)}</span>
          </li>
        );
      })}
    </ul>
  );
}
