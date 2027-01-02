import type { RoleName } from "@/api/types";
import { cn } from "@/lib/utils";

// Font Awesome 5.8.1 (free, CDN link in index.html) icon per role.
export const ROLE_ICONS: Record<RoleName, string> = {
  FARMER: "fa-seedling",
  SEER: "fa-eye",
  KNIGHT: "fa-chess-knight",
  SHERIFF: "fa-star",
  CARPENTER: "fa-hammer",
  HOBBIT: "fa-ring",
  KAMIKAZE: "fa-bomb",
  MASON: "fa-hard-hat",
  MEDIUM: "fa-ghost",
  SAM: "fa-user-shield",
  WOLF: "fa-paw",
  BERSERKER: "fa-fist-raised",
  DORKY: "fa-dizzy",
  EXPLORER: "fa-compass",
  GIUDA: "fa-coins",
  PUPPY: "fa-dog",
  ILLUSIONIST: "fa-magic",
  PLAGUE_SPREADER: "fa-biohazard",
  HAMSTER: "fa-cheese",
  JESTER: "fa-laugh-squint",
  WATCHMAN: "fa-binoculars",
  TRACKER: "fa-shoe-prints",
  HARLOT: "fa-key",
  WOLF_BOMBER: "fa-cut",
  FERRYMAN: "fa-ship",
  INNKEEPER: "fa-beer",
  FORGER: "fa-theater-masks",
  VULTURE: "fa-crow",
  HANGMAN: "fa-gavel",
  PIPER: "fa-music",
  GAMBLER: "fa-dice",
};

/** Role icon `<i>` with the role's FA class. */
export function RoleIcon({ role, className }: { role: RoleName; className?: string }) {
  return <i className={cn("fas", ROLE_ICONS[role], className)} aria-hidden="true" />;
}
