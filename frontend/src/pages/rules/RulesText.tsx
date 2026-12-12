import { useI18n } from "@/i18n";
import { RulesTextEn } from "./RulesTextEn";
import { RulesTextIt } from "./RulesTextIt";

/** The rulebook text in the current language (English is the original wording). */
export function RulesText({ className }: { className?: string }) {
  const { lang } = useI18n();
  return lang === "it" ? <RulesTextIt className={className} /> : <RulesTextEn className={className} />;
}
