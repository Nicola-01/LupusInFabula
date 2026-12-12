import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { RoleCard, RoleIcon, factionOf } from "@/components/lupus";
import { pickLang, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import type { Role } from "./helpers";

type Props = {
  role: Role | null;
  count?: number;
  onClose: () => void;
  onAdd?: (role: Role) => void;
};

/** Role description with the big card; with `onAdd`, an "Add to deck" button that closes the dialog. */
export function RoleInfoDialog({ role, count = 0, onClose, onAdd }: Props) {
  const { t, lang } = useI18n();
  const { roleLabel, factionLabel } = useLabels();
  return (
    <Dialog open={role !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="lf-paper max-h-[90vh] overflow-y-auto p-5 sm:max-w-md">
        {role && (
          <>
            <DialogHeader>
              <DialogTitle className="flex flex-wrap items-center gap-2 pr-8 font-lf-title text-xl">
                <span className="inline-flex items-center gap-2" style={{ color: factionOf(role.type).color }}>
                  <RoleIcon role={role.name} className="text-lg" />
                  {roleLabel(role.name)}
                </span>
                <span
                  className="inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 font-lf-heading text-sm font-bold"
                  style={{ backgroundColor: factionOf(role.type).color, color: factionOf(role.type).ink }}
                >
                  <i className={cn("fas", factionOf(role.type).icon)} aria-hidden="true" />
                  {factionLabel[role.type]}
                </span>
              </DialogTitle>
              {onAdd ? (
                <DialogDescription>
                  {role.minNumber > 1
                    ? t("newGame.info.range", { min: role.minNumber, n: role.maxNumber })
                    : t("newGame.info.max", { n: role.maxNumber })}
                </DialogDescription>
              ) : (
                <DialogDescription className="sr-only">{factionLabel[role.type]}</DialogDescription>
              )}
            </DialogHeader>
            <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-start">
              <RoleCard role={role.name} decorative className="w-44 shrink-0 sm:w-40" />
              <p className="text-[15px] leading-relaxed">{pickLang(role.description, lang)}</p>
            </div>
            {onAdd && (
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
            )}
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
