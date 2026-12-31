import { createContext, useContext } from "react";
import { cn } from "@/lib/utils";

// Per-user colours. Each gives >= 4.5:1 with the light text #fbf6ea (checked with the WCAG formula).
export const USER_COLORS = [
  { name: "Moss", hex: "#3d5a2a" },
  { name: "Wine", hex: "#7a1f2b" },
  { name: "Ochre", hex: "#8a5a12" },
  { name: "Slate", hex: "#3e5870" },
  { name: "Plum", hex: "#5b3a5e" },
  { name: "Teal", hex: "#1f5f5b" },
  { name: "Rust", hex: "#8f4a22" },
  { name: "Olive", hex: "#5e5a1e" },
  { name: "Indigo", hex: "#2f3570" },
  { name: "Sienna", hex: "#7d4330" },
  { name: "Forest", hex: "#224d2c" },
  { name: "Burgundy", hex: "#5c1a2a" },
];

// FNV-1a 32-bit over the UTF-16 code units; stable across reloads and browsers.
function hashName(s: string) {
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) h = Math.imul(h ^ s.charCodeAt(i), 0x01000193);
  return h >>> 0;
}

/** Colour hex for a user: a stable pick from USER_COLORS by username hash. */
export function userColor(username: string) {
  return USER_COLORS[hashName(username) % USER_COLORS.length].hex;
}

// Colours of the users on screen (e.g. the players of a game), so tokens deep in the tree need no prop.
const UserColorsContext = createContext<Record<string, string | null | undefined>>({});
export const UserColorsProvider = UserColorsContext.Provider;

const LIGHT_INK = "#fbf6ea";
const DARK_INK = "#1d1a16";

/** Text colour readable on `hex` (#rrggbb): dark ink on light backgrounds (WCAG relative luminance > 0.4). */
export function inkOn(hex: string): string {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  const L = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  return L > 0.4 ? DARK_INK : LIGHT_INK;
}

/** The user's colour: explicit `color`, else the one from UserColorsProvider, else the default pick. */
export function useUserColor(username: string, color?: string | null): { bg: string; ink: string } {
  const colors = useContext(UserColorsContext);
  const bg = color ?? colors[username] ?? userColor(username);
  return { bg, ink: inkOn(bg) };
}

const TOKEN_SIZES = { xs: "size-5 text-[9px]", sm: "size-7 text-[11px]", md: "size-10 text-sm", lg: "size-20 text-2xl" };

/** Round avatar with 1-2 initials on the user colour, brass ring. */
export function UserToken({ username, size = "md", color }: { username: string; size?: keyof typeof TOKEN_SIZES; color?: string | null }) {
  const initials = (username.match(/[A-Za-z0-9]/g) ?? ["?"]).slice(0, 2).join("").toUpperCase();
  const { bg, ink } = useUserColor(username, color);
  return (
    <span
      role="img"
      aria-label={username}
      title={username}
      className={cn("lf-token shrink-0", TOKEN_SIZES[size])}
      style={{ backgroundColor: bg, color: ink }}
    >
      {initials}
    </span>
  );
}
