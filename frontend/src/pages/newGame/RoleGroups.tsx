import { useState, type Dispatch, type SetStateAction } from "react";
import { ChevronDown } from "lucide-react";
import type { RoleType } from "@/api/types";
import { factionOf, FACTIONS } from "@/components/lupus";
import { plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { addOne, removeOne, type Counts, type Role } from "./helpers";
import { RoleInfoDialog } from "./RoleInfoDialog";
import { RoleTile } from "./RoleTile";

type Props = {
  roles: Role[];
  counts: Counts;
  setCounts: Dispatch<SetStateAction<Counts>>;
};

/** Roles grouped by faction in collapsible sections (all open by default), with the role info dialog. Shared by the wizard and the deck editor. */
export function RoleGroups({ roles, counts, setCounts }: Props) {
  const { t } = useI18n();
  const { factionLabel } = useLabels();
  const [closed, setClosed] = useState<RoleType[]>([]);
  const [info, setInfo] = useState<Role | null>(null);
  const toggle = (k: RoleType) => setClosed((c) => (c.includes(k) ? c.filter((x) => x !== k) : [...c, k]));

  const add = (role: Role) => setCounts((c) => addOne(c, role));
  const remove = (role: Role) => setCounts((c) => removeOne(c, role));

  return (
    <>
      <div className="flex flex-col gap-6">
        {(Object.keys(FACTIONS) as RoleType[]).map((k) => {
          const group = roles.filter((r) => r.type === k);
          if (group.length === 0) return null;
          const isClosed = closed.includes(k);
          const cards = group.reduce((n, r) => n + (counts[r.name] ?? 0), 0);
          return (
            <section key={k} className="flex flex-col gap-3">
              <h3 className="m-0">
                <button
                  type="button"
                  aria-expanded={!isClosed}
                  aria-controls={`roles-${k}`}
                  onClick={() => toggle(k)}
                  className="flex w-full items-center gap-2 border-b-2 pb-1.5 text-left font-lf-heading text-lg font-bold"
                  style={{ borderColor: factionOf(k).color, color: factionOf(k).color }}
                >
                  <i className={cn("fas", factionOf(k).icon)} aria-hidden="true" />
                  <span>{factionLabel[k]}</span>
                  <span className="text-sm font-normal text-lf-ink2">{plural(t, "newGame.card", cards)}</span>
                  <ChevronDown aria-hidden="true" className={cn("ml-auto size-5 text-lf-ink2 motion-safe:transition-transform", isClosed && "-rotate-90")} />
                </button>
              </h3>
              {!isClosed && (
                <div id={`roles-${k}`} className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4">
                  {group.map((role) => (
                    <RoleTile key={role.name} role={role} count={counts[role.name] ?? 0} onAdd={add} onRemove={remove} onInfo={setInfo} />
                  ))}
                </div>
              )}
            </section>
          );
        })}
      </div>

      <RoleInfoDialog
        role={info}
        count={info ? (counts[info.name] ?? 0) : 0}
        onClose={() => setInfo(null)}
        onAdd={add}
      />
    </>
  );
}
