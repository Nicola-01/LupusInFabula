import { FACTIONS } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";

/** The seer's answer as a pill: faction icon and the visible words (pack / not pack), so it does not rely on the colour alone. The answer is about the pack, not the wolf role: berserker, explorer... count too. */
export function WolfBadge({ wolf }: { wolf: boolean }) {
  const { t } = useI18n();
  return (
    <span
      className={cn(
        "inline-flex shrink-0 items-center gap-1 rounded-full px-2 py-0.5 text-sm font-bold whitespace-nowrap",
        wolf ? "bg-lf-wax text-lf-wax-text" : "bg-lf-faction-good text-lf-faction-good-ink",
      )}
    >
      <i className={cn("fas", wolf ? FACTIONS.EVIL.icon : FACTIONS.GOOD.icon)} aria-hidden="true" />
      {t(wolf ? "game.log.wolf" : "game.log.notWolf")}
    </span>
  );
}
