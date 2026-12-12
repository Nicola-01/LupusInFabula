import { useI18n } from "@/i18n";

// Same rules as LoginSignupController (backend): 8-20 non-space characters, with a digit,
// an uppercase, a lowercase and a symbol (anything that is not a word character, space or ':').
// Only a hint on the input format, not a game rule.
export function usePasswordRules() {
  const { t } = useI18n();
  return [
    { label: t("auth.rules.length"), test: (v: string) => /^\S{8,20}$/.test(v) },
    { label: t("auth.rules.upper"), test: (v: string) => /[A-Z]/.test(v) },
    { label: t("auth.rules.lower"), test: (v: string) => /[a-z]/.test(v) },
    { label: t("auth.rules.digit"), test: (v: string) => /\d/.test(v) },
    { label: t("auth.rules.symbol"), test: (v: string) => /[^\w\s:]/.test(v) },
  ];
}
