import { useState } from "react";
import type { RoleName } from "@/api/types";
import { RoleIcon, FactionBadge, RoleCard, CardBack } from "@/components/lupus";
import { useRoles } from "@/lib/useRoles";
import { cn } from "@/lib/utils";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

/** The player's own role card: face down until tapped, tap again to hide it. */
export function MyCard({ role }: { role: RoleName }) {
  const [up, setUp] = useState(false);
  const roles = useRoles();
  const type = roles?.get(role)?.type;
  const { t } = useI18n();
  const { roleLabel } = useLabels();

  return (
    <div className="flex flex-col items-center gap-3">
      <button
        type="button"
        aria-label={t("game.card.label")}
        aria-pressed={up}
        onClick={() => setUp((v) => !v)}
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

      <p className="flex items-center gap-2 font-lf-heading text-lg font-bold">
        <RoleIcon role={role} />
        {roleLabel(role)}
      </p>
      {type && <FactionBadge type={type} />}
    </div>
  );
}
