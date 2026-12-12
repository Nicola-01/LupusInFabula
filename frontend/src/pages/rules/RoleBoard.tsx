import type { RoleType, S } from "@/api/types";
import { FACTIONS } from "@/components/lupus";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { useI18n, type MessageKey } from "@/i18n";
import { RoleCarousel } from "./RoleCarousel";

type Role = S["RoleResponse"];

// Faction blurbs are not in the API: they come from the dictionary (rules area).
const FACTION_BLURB: Record<RoleType, MessageKey> = {
  GOOD: "rules.blurb.GOOD",
  EVIL: "rules.blurb.EVIL",
  VICTORY_STEALER: "rules.blurb.VICTORY_STEALER",
  NEUTRAL: "rules.blurb.NEUTRAL",
};

/** One faction block: coloured header with icon, blurb, then the role carousel. */
export function RoleBoard({ type, roles }: { type: RoleType; roles: Role[] }) {
  const { t } = useI18n();
  const { factionLabel } = useLabels();
  const faction = FACTIONS[type];
  const label = factionLabel[type];
  const headingId = `board-${type}`;

  return (
    <section aria-labelledby={headingId} className="rules-board overflow-hidden rounded-md border-[6px] border-lf-brass">
      <header className="flex items-center gap-2 border-b-2 border-lf-brass px-4 py-3 sm:px-6" style={{ background: faction.color, color: faction.ink }}>
        <i className={cn("fas", faction.icon, "w-5 text-center")} aria-hidden="true" />
        <h3 id={headingId} className="font-lf-title text-xl font-bold uppercase">{label}</h3>
      </header>
      <p className="lf-paper mx-4 mt-4 px-4 py-2 text-[15px] leading-snug sm:mx-6">{t(FACTION_BLURB[type])}</p>
      <RoleCarousel label={label} roles={roles} />
    </section>
  );
}
