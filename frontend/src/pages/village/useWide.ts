import { useSyncExternalStore } from "react";

const QUERY = "(min-width: 1024px)";

/** True from the lg breakpoint up: the details go to a side column instead of a bottom sheet. */
export function useWide(): boolean {
  return useSyncExternalStore(
    (onChange) => {
      const mq = window.matchMedia(QUERY);
      mq.addEventListener("change", onChange);
      return () => mq.removeEventListener("change", onChange);
    },
    () => window.matchMedia(QUERY).matches,
    () => false,
  );
}
