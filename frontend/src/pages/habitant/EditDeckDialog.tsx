import { useState } from "react";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Skeleton } from "@/components/ui/skeleton";
import { plural, useI18n } from "@/i18n";
import { errorText } from "@/lib/errors";
import { type RoleMap, useRoles } from "@/lib/useRoles";
import { nonZero, totalOf, type Counts } from "@/pages/newGame/helpers";
import { RoleGroups } from "@/pages/newGame/RoleGroups";

type Props = {
  /** the deck to edit, "new" to create one, null when closed */
  deck: S["DeckResponse"] | "new" | null;
  onClose: () => void;
  onSaved: () => void;
};

/** Edit a saved deck (or create one with "new"): name and role counts, in the same faction groups as the new-village deck builder. */
export function EditDeckDialog({ deck, onClose, onSaved }: Props) {
  const { t } = useI18n();
  const roles = useRoles();

  return (
    <Dialog open={deck != null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="sm:max-w-4xl">
        <DialogHeader>
          <DialogTitle>{t(deck === "new" ? "habitant.decks.newTitle" : "habitant.decks.editTitle")}</DialogTitle>
        </DialogHeader>
        {deck && roles ? (
          // keyed by deck: a different deck gets fresh name and counts
          <EditForm key={deck === "new" ? "new" : deck.id} deck={deck === "new" ? null : deck} roles={roles} onClose={onClose} onSaved={onSaved} />
        ) : (
          <Skeleton className="h-64 w-full" />
        )}
      </DialogContent>
    </Dialog>
  );
}

function EditForm({ deck, roles, onClose, onSaved }: { deck: S["DeckResponse"] | null; roles: RoleMap; onClose: () => void; onSaved: () => void }) {
  const { t } = useI18n();
  const [name, setName] = useState(deck?.name ?? "");
  const [counts, setCounts] = useState<Counts>({ ...deck?.roles });
  const [saving, setSaving] = useState(false);
  const total = totalOf(counts);
  const canSave = name.trim() !== "" && total > 0 && !saving;
  const all = [...roles.values()];

  async function save() {
    setSaving(true);
    try {
      const body: S["DeckRequest"] = { name: name.trim(), players: totalOf(nonZero(counts)), roles: nonZero(counts) };
      if (deck) {
        await api.put("/user/me/deck/" + deck.id, body);
        toast.success(t("habitant.decks.saved"));
      } else {
        await api.post("/user/me/deck", body);
        toast.success(t("habitant.decks.created"));
      }
      onSaved();
      onClose();
    } catch (e) {
      toast.error(errorText(e, t));
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <div className="flex max-h-[70vh] flex-col gap-4 overflow-y-auto pr-2 lf-scroll">
        <div className="flex flex-col gap-2">
          <Label htmlFor="deck-name">{t("habitant.decks.name")}</Label>
          <Input id="deck-name" value={name} onChange={(e) => setName(e.target.value)} />
        </div>

        <RoleGroups roles={all} counts={counts} setCounts={setCounts} />
      </div>

      <DialogFooter className="items-center">
        <span className="mr-auto text-sm text-lf-ink2">{plural(t, "newGame.card", total)}</span>
        <Button type="button" variant="outline" onClick={onClose}>
          {t("common.cancel")}
        </Button>
        <Button type="button" disabled={!canSave} onClick={save}>
          {t("common.save")}
        </Button>
      </DialogFooter>
    </>
  );
}
