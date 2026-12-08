import { Info, Minus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { factionOf, RoleCard } from "@/components/lupus";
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

/** Role card: tap adds one copy; the "−" and the count sit on the card, the info button in the corner. */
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
        <span className="flex items-center justify-between gap-1 px-1 pt-1.5 pb-1 font-lf-heading text-sm font-bold">
          {label}
          {full && <span className="text-xs font-normal text-lf-rubric">{t("newGame.tile.max")}</span>}
        </span>
        <span className="block h-2 rounded-[1px]" style={{ background: factionOf(role.type).color }} aria-hidden="true" />
      </button>

      <Button
        type="button"
        variant="outline"
        size="icon"
        onClick={() => onInfo(role)}
        aria-label={t("newGame.tile.about", { name: label })}
        className="absolute top-1.5 left-1.5 z-10 size-9 rounded-full border-2 border-lf-brass bg-lf-paper text-lf-ink shadow"
      >
        <Info />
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
          <span className="pr-2 text-sm" aria-hidden="true">×{count}</span>
        </div>
      )}
    </div>
  );
}
