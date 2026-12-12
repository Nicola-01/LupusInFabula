import { useState } from "react";
import type { RoleName } from "@/api/types";
import { RoleCard } from "@/components/lupus";
import { useLabels } from "@/lib/labels";
import { useRoles } from "@/lib/useRoles";
import { RoleInfoDialog } from "@/pages/newGame/RoleInfoDialog";
import type { Role } from "@/pages/newGame/helpers";

/** The deck of the game: one small card per role with its count; tap a card for its description. */
export function DeckPanel({ deck }: { deck: Record<string, number> }) {
  const { roleLabel } = useLabels();
  const roles = useRoles();
  const [info, setInfo] = useState<Role | null>(null);

  return (
    <>
      <ul className="grid grid-cols-4 gap-x-1 gap-y-4 pt-2">
        {Object.entries(deck).map(([name, n]) => {
          const r = name as RoleName;
          return (
            <li key={name} className="flex min-w-0 flex-col items-center gap-1 text-center">
              <button
                type="button"
                className="rounded-[10px] transition-transform hover:-translate-y-0.5 focus-visible:outline-2 focus-visible:outline-lf-brass"
                aria-label={roleLabel(r)}
                onClick={() => setInfo(roles?.get(r) ?? null)}
              >
                <span className="relative">
                  <RoleCard role={r} size="sm" decorative />
                  <span
                    aria-hidden="true"
                    className="absolute -top-2 -right-2 rounded-full border-2 border-lf-brass bg-lf-brass px-1 text-[11px] font-bold text-[#1f160f]"
                  >
                    ×{n}
                  </span>
                </span>
              </button>
              <span className="w-full truncate text-xs">{roleLabel(r)}</span>
            </li>
          );
        })}
      </ul>
      <RoleInfoDialog role={info} onClose={() => setInfo(null)} />
    </>
  );
}
