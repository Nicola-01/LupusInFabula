import type { Lang } from "./translate";

const LOCALE: Record<Lang, string> = { en: "en-GB", it: "it-IT" };

export function formatDate(iso: string | null | undefined, lang: Lang): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleString(LOCALE[lang], { dateStyle: "short", timeStyle: "short" });
}

// "2026-03-14" -> local midnight, so no UTC one-day shift.
export function formatDay(isoDate: string | null | undefined, lang: Lang): string {
  const match = isoDate ? /^(\d{4})-(\d{2})-(\d{2})$/.exec(isoDate) : null;
  if (!match) return "";
  const date = new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
  return date.toLocaleDateString(LOCALE[lang], { dateStyle: "medium" });
}

/** Picks the text in `lang` from a backend multi-language field, English if missing. */
export function pickLang(text: Record<string, string> | undefined, lang: Lang): string {
  return text?.[lang] ?? text?.en ?? "";
}
