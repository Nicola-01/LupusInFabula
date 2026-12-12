import { en } from "./en";
import { it } from "./it";

export type Lang = "en" | "it";
export type MessageKey = keyof typeof en;

const dictionaries: Record<Lang, Record<string, string>> = { en, it };

// Replaces {name} with vars.name; unknown placeholders stay as they are.
export function interpolate(text: string, vars?: Record<string, string | number>): string {
  if (!vars) return text;
  return text.replace(/\{(\w+)\}/g, (match, name: string) =>
    name in vars ? String(vars[name]) : match,
  );
}

// Missing in the language -> English -> the key itself.
export function translate(
  lang: Lang,
  key: MessageKey,
  vars?: Record<string, string | number>,
): string {
  return interpolate(dictionaries[lang][key] ?? en[key] ?? key, vars);
}
