import { CopyPlus, Pencil, Trash2 } from "lucide-react";
import { useState } from "react";
import type { RoleName, S } from "@/api/types";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { RoleCard } from "@/components/lupus";
import { plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { totalOf } from "./helpers";

type Props = {
  deck: S["DeckResponse"];
  on?: boolean;
  onApply?: () => void;
  onDelete?: () => void;
  onEdit?: () => void;
  onCopy?: () => void;
};

/** A saved deck as a tile: its name, card count and role cards. Shared by the new-village presets and the profile's deck list. */
export function DeckTile({ deck, on = false, onApply, onDelete, onEdit, onCopy }: Props) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  const [pending, setPending] = useState(false);
  const inDeck = Object.entries(deck.roles).filter(([, n]) => n > 0);
  const summary = inDeck.map(([role, n]) => `${n} ${roleLabel(role)}`).join(", ");

  // right padding on the name row only leaves room for the absolute button group (one or two icon buttons)
  const buttonCount = Number(!!onCopy) + Number(!!onDelete) + Number(!!onEdit && !!onDelete);
  const namePad = buttonCount >= 2 ? "pr-16" : "pr-9";

  const content = (
    <>
      <span className={cn("flex items-center gap-2", namePad)}>
        <span className="font-lf-heading text-sm font-bold text-lf-ink">{deck.name}</span>
        <span className="rounded-full bg-lf-brass px-2 py-0.5 text-xs leading-none font-bold text-[#1f160f]">{plural(t, "newGame.card", totalOf(deck.roles))}</span>
      </span>
      <ul aria-hidden="true" className="flex flex-wrap gap-x-1.5 gap-y-2 pt-1">
        {inDeck.map(([role, n]) => (
          <li key={role} title={roleLabel(role)} className="relative w-8 shrink-0">
            <RoleCard role={role as RoleName} size="sm" className="w-full" />
            <span className="absolute -top-1.5 -right-1.5 z-10 rounded-full bg-lf-brass px-1 text-[10px] leading-4 font-bold text-[#1f160f] shadow">×{n}</span>
          </li>
        ))}
      </ul>
      <span className="sr-only">{summary}</span>
    </>
  );
  const layout = "flex h-full w-full flex-col items-start justify-start gap-2 px-3 pt-2 pb-3 text-left";

  return (
    <div
      className={cn(
        "relative min-h-44 w-60 shrink-0 rounded-lg border-2 transition-colors",
        on ? "border-lf-felt bg-lf-felt/15 shadow-[0_0_0_2px_var(--lf-felt)]" : "border-lf-brass/70 bg-lf-paper hover:border-lf-brass",
      )}
    >
      {onApply ? (
        <button type="button" aria-pressed={on} onClick={onApply} className={layout}>
          {content}
        </button>
      ) : (
        <div className={layout}>{content}</div>
      )}

      {(onCopy || onDelete) && (
        <>
          <div className="absolute top-0.5 right-0.5 flex">
            {onCopy && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                aria-label={t("habitant.decks.copy", { name: deck.name })}
                title={t("habitant.decks.copy", { name: deck.name })}
                onClick={onCopy}
                className="size-8 rounded-full"
              >
                <CopyPlus className="size-4" />
              </Button>
            )}
            {onDelete && onEdit && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                aria-label={t("habitant.decks.edit", { name: deck.name })}
                onClick={onEdit}
                className="size-8 rounded-full"
              >
                <Pencil className="size-4" />
              </Button>
            )}
            {onDelete && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                aria-label={t("newGame.presets.delete", { name: deck.name })}
                onClick={() => setPending(true)}
                className="size-8 rounded-full"
              >
                <Trash2 className="size-4" />
              </Button>
            )}
          </div>

          <AlertDialog open={pending} onOpenChange={setPending}>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>{t("newGame.presets.confirmTitle", { name: deck.name })}</AlertDialogTitle>
                <AlertDialogDescription>{t("newGame.presets.confirmText")}</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>{t("common.cancel")}</AlertDialogCancel>
                <AlertDialogAction
                  variant="destructive"
                  className="border border-lf-wax"
                  onClick={() => {
                    onDelete?.();
                    setPending(false);
                  }}
                >
                  {t("common.delete")}
                </AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </>
      )}
    </div>
  );
}
