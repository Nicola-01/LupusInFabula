import { useLayoutEffect, useRef } from "react";

/** Largest whole px size in [min, max] for which fits(px) is true (min if none). Binary search: fits must be monotonic. */
export function fitSize(fits: (px: number) => boolean, min: number, max: number): number {
  let lo = min, hi = max;
  while (lo < hi) {
    const mid = Math.ceil((lo + hi) / 2);
    if (fits(mid)) lo = mid; else hi = mid - 1;
  }
  return lo;
}

/** Ref for a text box: sets its font-size to the largest that fits its own box (no overflow), again on resize or when `text` changes. */
export function useFitText<T extends HTMLElement>(min: number, max: number, text: string) {
  const ref = useRef<T>(null);
  useLayoutEffect(() => {
    const el = ref.current;
    if (!el) return;
    const fit = () => {
      const fits = (px: number) => {
        el.style.fontSize = `${px}px`;
        return el.scrollHeight <= el.clientHeight && el.scrollWidth <= el.clientWidth;
      };
      el.style.fontSize = `${fitSize(fits, min, max)}px`;
    };
    fit();
    const ro = new ResizeObserver(fit);
    ro.observe(el.parentElement ?? el);
    return () => ro.disconnect();
  }, [min, max, text]);
  return ref;
}
