import { Badge } from "@/components/ui/badge";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import type { Tone } from "./play/instruction";

const ICON: Record<Tone, string> = { act: "fa-hand-pointer", ready: "fa-check", wait: "fa-hourglass-half" };
// the medallion: a token of the table (brass ring); brass for what you must do, felt for what you can confirm, paper for waiting
const MEDALLION: Record<Tone, string> = {
  act: "bg-lf-brass text-lf-ink dark:text-lf-paper",
  ready: "bg-lf-felt text-lf-on-felt",
  wait: "bg-lf-paper text-lf-ink2",
};

/**
 * The one sentence the player reads above the table, as wide as the table. The live region stays mounted (so a change is read out);
 * the sentence itself fades in when it changes. Nothing is drawn when there is no text: the region then takes no room.
 * `icon` replaces the tone's icon (the face-down card). `dead` adds a "You are dead" badge after the sentence.
 */
export function InstructionBar({ text, tone, icon, dead = false }: { text: string; tone: Tone; icon?: string; dead?: boolean }) {
  const { t } = useI18n();
  return (
    <div aria-live="polite" className={cn("mx-auto w-full max-w-[620px]", !text && "-mb-4")}>
      {text && (
        <div key={text} className="flex items-center gap-3 border-y border-lf-brass/70 bg-lf-hl px-3 py-2.5 animate-in fade-in duration-300 motion-reduce:animate-none">
          <span className={cn("grid size-10 shrink-0 place-items-center rounded-full border-2 border-lf-brass", MEDALLION[tone])}>
            <i className={cn("fas", icon ?? ICON[tone])} aria-hidden="true" />
          </span>
          <p className="font-lf-heading text-base text-balance text-lf-ink">{text}</p>
          {dead && (
            <Badge variant="outline" className="ml-auto border-lf-brass text-lf-ink2">
              <i className="fas fa-skull" aria-hidden="true" />
              {t("game.youAreDead")}
            </Badge>
          )}
        </div>
      )}
    </div>
  );
}
