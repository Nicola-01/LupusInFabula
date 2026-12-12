import type { RoleType } from "@/api/types";
import { cn } from "@/lib/utils";

// Colours are the --lf-faction-* tokens (index.css); icons are Font Awesome 5.8.1.
type Faction = { label: string; icon: string; color: string; ink: string };
export const FACTIONS: Record<RoleType, Faction> = {
  GOOD: { label: "Villagers", icon: "fa-fire-alt", color: "var(--lf-faction-good)", ink: "var(--lf-faction-good-ink)" },
  EVIL: { label: "Wolf pack", icon: "fa-moon", color: "var(--lf-faction-evil)", ink: "var(--lf-faction-evil-ink)" },
  VICTORY_STEALER: { label: "Victory stealer", icon: "fa-user-secret", color: "var(--lf-faction-stealer)", ink: "var(--lf-faction-stealer-ink)" },
  NEUTRAL: { label: "Neutral", icon: "fa-theater-masks", color: "var(--lf-faction-neutral)", ink: "var(--lf-faction-neutral-ink)" },
};

// a type the frontend does not know yet (newer API): neutral brass and ink instead of a crash
const UNKNOWN_FACTION: Faction = { label: "", icon: "fa-question", color: "var(--lf-brass)", ink: "var(--lf-ink)" };

/** The faction of a role type, or the neutral fallback for an unknown one. */
export const factionOf = (type: RoleType): Faction => FACTIONS[type] ?? UNKNOWN_FACTION;

/** Faction chip: icon + label on the faction colour. */
export function FactionBadge({ type, className }: { type: RoleType; className?: string }) {
  const f = FACTIONS[type];
  if (!f) return null; // unknown type: show nothing rather than crash
  return (
    <span
      className={cn("inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium", className)}
      style={{ backgroundColor: f.color, color: f.ink }}
    >
      <i className={cn("fas", f.icon)} aria-hidden="true" />
      {f.label}
    </span>
  );
}
