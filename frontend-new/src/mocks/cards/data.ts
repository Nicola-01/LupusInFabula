import type { RoleName, RoleType } from "@/api/types";

export type Sample = { role: RoleName; type: RoleType; name: string; description: string };
export type Size = "lg" | "md" | "sm";

// One role per faction: GOOD, EVIL, VICTORY_STEALER, NEUTRAL (texts from backend Role.java).
export const SAMPLES: Sample[] = [
  {
    role: "SEER",
    type: "GOOD",
    name: "Seer",
    description:
      "He is a peasant during the day, like any other. At night, he can ask the mayor if a player is a wolf. If he probes the hamster, it dies, but the seer remains uninformed of their role and death.",
  },
  {
    role: "WOLF",
    type: "EVIL",
    name: "Wolf",
    description:
      "Those who sow terror in the small village of Tabula. The wolves know each other and at night they agree to kill a character by deciding who among them will go and maul him.",
  },
  {
    role: "HAMSTER",
    type: "VICTORY_STEALER",
    name: "Hamster",
    description:
      "He is a farmer during the day, but at night he is invulnerable to wolves. If the seer probes him or the guard protects him, he dies. The hamster wins if he survives with the villagers.",
  },
  {
    role: "ILLUSIONIST",
    type: "NEUTRAL",
    name: "Illusionist",
    description: "He chooses a player during the night and blocks his power for that night.",
  },
];

// Card width per size; cn() lets a caller override it (e.g. w-12 on the table).
export const CARD_WIDTH: Record<Size, string> = { lg: "w-52", md: "w-36", sm: "w-10" };

/** Current PNG card, e.g. HAMSTER -> /media/cards/hamster.png */
export const pngPath = (role: RoleName) =>
  `/media/cards/${encodeURIComponent(role.toLowerCase().replaceAll("_", " "))}.png`;
