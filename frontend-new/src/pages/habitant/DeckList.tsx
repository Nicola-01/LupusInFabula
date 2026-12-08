import type { ReactNode } from "react";
import { Layers, Trash2 } from "lucide-react";
import type { RoleName, S } from "@/api/types";
import { Panel, RoleIcon } from "@/components/lupus";
import { useLabels } from "@/lib/labels";
import { plural, useI18n } from "@/i18n";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";

export function DeckList({
  decks,
  onDelete,
  empty,
}: {
  decks: S["DeckResponse"][];
  onDelete?: (id: string) => void;
  empty?: ReactNode;
}) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  if (decks.length === 0) {
    return (
      <Panel className="flex flex-col items-center gap-3 px-6 py-12 text-center">
        <Layers className="size-10 text-lf-brass" aria-hidden="true" />
        <p className="font-lf-heading text-lg font-semibold">{t("habitant.decks.empty")}</p>
        {empty}
      </Panel>
    );
  }

  return (
    <ul className="flex flex-col gap-3">
      {decks.map((d) => (
        <li key={d.id} className="flex items-start gap-3 border border-lf-brass bg-lf-hl p-3">
          <div className="min-w-0 flex-1 space-y-2">
            <div>
              <p className="font-lf-heading font-bold break-words">{d.name}</p>
              {d.players > 0 && <p className="text-sm text-lf-ink2">{plural(t, "habitant.decks.players", d.players)}</p>}
            </div>
            <div className="flex flex-wrap gap-1.5">
              {Object.entries(d.roles).map(([role, n]) => (
                <Badge key={role} variant="outline" className="gap-1.5 border-lf-brass bg-lf-paper text-lf-ink">
                  <RoleIcon role={role as RoleName} className="text-lf-brass" />
                  {roleLabel(role)} × {n}
                </Badge>
              ))}
            </div>
          </div>
          {onDelete && (
            <Button variant="ghost" size="icon" aria-label={t("habitant.decks.deleteAria", { name: d.name })} onClick={() => onDelete(d.id)}>
              <Trash2 />
            </Button>
          )}
        </li>
      ))}
    </ul>
  );
}
