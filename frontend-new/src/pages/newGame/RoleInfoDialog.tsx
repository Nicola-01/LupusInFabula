import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { RoleCard } from "@/components/lupus";
import { pickLang, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import type { Role } from "./helpers";

type Props = {
  role: Role | null;
  count: number;
  onClose: () => void;
  onAdd: (role: Role) => void;
};

/** Role description with the big card; "Add to deck" closes the dialog. */
export function RoleInfoDialog({ role, count, onClose, onAdd }: Props) {
  const { t, lang } = useI18n();
  const { roleLabel, factionLabel } = useLabels();
  return (
    <Dialog open={role !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="lf-paper max-h-[90vh] overflow-y-auto p-5 sm:max-w-md">
        {role && (
          <>
            <DialogHeader>
              <DialogTitle className="font-lf-title text-xl text-lf-rubric">{roleLabel(role.name)}</DialogTitle>
              <DialogDescription>
                {role.minNumber > 1
                  ? t("newGame.info.range", { faction: factionLabel[role.type], min: role.minNumber, n: role.maxNumber })
                  : t("newGame.info.max", { faction: factionLabel[role.type], n: role.maxNumber })}
              </DialogDescription>
            </DialogHeader>
            <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-start">
              <RoleCard role={role.name} decorative className="w-44 shrink-0 sm:w-40" />
              <p className="text-[15px] leading-relaxed">{pickLang(role.description, lang)}</p>
            </div>
            <div className="flex gap-2">
              <Button type="button" variant="outline" className="h-11 flex-1" onClick={onClose}>
                {t("newGame.close")}
              </Button>
              <Button
                type="button"
                className="h-11 flex-1"
                disabled={count >= role.maxNumber}
                onClick={() => {
                  onAdd(role);
                  onClose();
                }}
              >
                {t("newGame.info.add")}
              </Button>
            </div>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
