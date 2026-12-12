import type { RoleName } from "@/api/types";
import { RoleCard, CardBack } from "@/components/lupus";
import { cn } from "@/lib/utils";
import { useI18n } from "@/i18n";

/** The player's own role card: face down until tapped, tap again to hide it. The parent keeps the state: the table's cards follow it. */
export function MyCard({ role, up, onToggle }: { role: RoleName; up: boolean; onToggle: () => void }) {
  const { t } = useI18n();

  return (
    <div className="flex flex-col items-center gap-3">
      {/* both texts share one grid cell and flip into each other with the card (500ms) */}
      <p className="grid justify-items-center text-sm text-lf-ink2 [perspective:300px] *:col-start-1 *:row-start-1" aria-live="polite">
        <span aria-hidden={up} className={cn("transition-[opacity,transform] duration-500 motion-reduce:transition-none", up && "[transform:rotateX(90deg)] opacity-0")}>
          {t("game.card.tapToSee")}
        </span>
        <span aria-hidden={!up} className={cn("transition-[opacity,transform] duration-500 motion-reduce:transition-none", !up && "[transform:rotateX(90deg)] opacity-0")}>
          {t("game.card.tapToHide")}
        </span>
      </p>
      <button
        type="button"
        aria-label={t("game.card.label")}
        aria-pressed={up}
        onClick={onToggle}
        className="relative aspect-[5/7] w-52 rounded-sm outline-none [perspective:900px] focus-visible:ring-2 focus-visible:ring-lf-focus"
      >
        <span
          className={cn(
            "absolute inset-0 transition-transform duration-500 [transform-style:preserve-3d] motion-reduce:transition-none",
            up && "[transform:rotateY(180deg)]",
          )}
        >
          <CardBack className="absolute inset-0 size-full [backface-visibility:hidden]" />
          <RoleCard role={role} decorative className="absolute inset-0 size-full [backface-visibility:hidden] [transform:rotateY(180deg)]" />
        </span>
      </button>
    </div>
  );
}
