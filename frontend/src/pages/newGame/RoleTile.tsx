import { Info, Minus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { RoleCard } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import type { Role } from "./helpers";

type Props = {
  role: Role;
  count: number;
  onAdd: (role: Role) => void;
  onRemove: (role: Role) => void;
  onInfo: (role: Role) => void;
};

/** Role card: tap adds one copy; the "−" and the count sit on the card, the info button in the bottom-right corner. */
export function RoleTile({ role, count, onAdd, onRemove, onInfo }: Props) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  const label = roleLabel(role.name);
  const full = count >= role.maxNumber;
  const selected = count > 0;

  return (
    <div className="relative">
      <button
        type="button"
        disabled={full}
        onClick={() => onAdd(role)}
        onContextMenu={(e) => e.preventDefault()}
        aria-label={full ? t("newGame.tile.addFull", { name: label }) : t("newGame.tile.add", { name: label })}
        className={cn(
          "lf-paper flex w-full flex-col overflow-hidden p-1.5 text-left motion-safe:transition-transform motion-safe:active:scale-[.97] disabled:cursor-not-allowed disabled:opacity-80",
          selected && "shadow-[0_0_0_3px_var(--lf-felt),0_0_16px_4px_rgba(63,122,77,.55)]",
        )}
      >
        <RoleCard role={role.name} size="md" decorative className="w-full" />
      </button>

      <Button
        type="button"
        variant="outline"
        size="icon"
        onClick={() => onInfo(role)}
        aria-label={t("newGame.tile.about", { name: label })}
        className="absolute right-2 bottom-2 z-10 size-8 rounded-full border-2 border-lf-brass bg-lf-brass text-[#1f160f] shadow-[0_2px_4px_rgba(0,0,0,.35)] hover:bg-lf-brass hover:brightness-110"
      >
        <Info className="size-4" strokeWidth={2.5} />
      </Button>

      {selected && (
        <div className="absolute top-1 right-1 z-10 flex items-center rounded-full border-2 border-lf-brass bg-lf-brass font-bold text-[#1f160f] shadow-[0_2px_4px_rgba(0,0,0,.35)]">
          <Button
            type="button"
            variant="ghost"
            size="icon"
            onClick={() => onRemove(role)}
            aria-label={t("newGame.tile.remove", { name: label })}
            className="size-8 rounded-full hover:bg-black/10"
          >
            <Minus />
          </Button>
          <span className="pr-2 text-sm" aria-hidden="true">
            ×{count}
            {full && <span className="ml-1 text-[10px] uppercase">{t("newGame.tile.max")}</span>}
          </span>
        </div>
      )}
    </div>
  );
}
