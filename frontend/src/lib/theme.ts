import { useEffect } from "react";

export type ThemeMode = "light" | "dark" | "auto" | "dynamic";
export type GamePhase = "NIGHT" | "DAY";

const THEME_KEY = "theme";
const DARK_QUERY = "(prefers-color-scheme: dark)";
const MODES: readonly ThemeMode[] = ["light", "dark", "auto", "dynamic"];

// Phase of the game page currently mounted (null elsewhere); set by useGamePhaseTheme.
let gamePhase: GamePhase | null = null;
// false until the first applyTheme: the initial theme must not animate.
let themeApplied = false;

function isMode(v: string | null): v is ThemeMode {
  return MODES.some((m) => m === v);
}

/** Stored mode; "dynamic" when nothing (or garbage) is stored. */
export function getThemeMode(): ThemeMode {
  const stored = localStorage.getItem(THEME_KEY);
  return isMode(stored) ? stored : "dynamic";
}

/** Dark when the OS asks for it. */
function systemIsDark() {
  return window.matchMedia(DARK_QUERY).matches;
}

/** The theme a mode gives right now: dynamic follows the game phase on a game page (night = dark), else the system. */
function resolveIsDark(mode: ThemeMode): boolean {
  if (mode === "light" || mode === "dark") return mode === "dark";
  if (mode === "dynamic" && gamePhase) return gamePhase === "NIGHT";
  return systemIsDark();
}

/** Toggles the `dark` class on <html> (the shadcn/F dark switch); the change cross-fades when the browser can. */
export function applyTheme() {
  const dark = resolveIsDark(getThemeMode());
  const root = document.documentElement;
  const first = !themeApplied;
  themeApplied = true;
  if (root.classList.contains("dark") === dark) return;
  const toggle = () => root.classList.toggle("dark", dark);
  const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  // first paint (no class decided yet) and unsupported browsers switch instantly
  if (reduce || !document.startViewTransition || first) toggle();
  else document.startViewTransition(toggle);
}

/** Stores the mode and applies it. */
export function setThemeMode(mode: ThemeMode) {
  localStorage.setItem(THEME_KEY, mode);
  applyTheme();
}

/** Game pages call this with the phase: while mounted (and mode is dynamic) the phase decides the theme. */
export function useGamePhaseTheme(phase: GamePhase | null) {
  useEffect(() => {
    gamePhase = phase;
    applyTheme();
  }, [phase]);
  // Reset on unmount only: a reset between two phases would switch to the system theme and back, and the second
  // view transition would cancel the first and snap.
  useEffect(
    () => () => {
      gamePhase = null;
      applyTheme();
    },
    [],
  );
}

// OS scheme changes matter for auto and dynamic (light/dark ignore it, so re-applying is harmless).
if (typeof window !== "undefined") {
  window.matchMedia(DARK_QUERY).addEventListener("change", applyTheme);
}
