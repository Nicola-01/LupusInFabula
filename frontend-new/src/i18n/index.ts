// Public API of the i18n module: import everything from "@/i18n".
export { I18nProvider } from "./I18nProvider";
export { useI18n, type I18nContextValue, type TranslateFn } from "./context";
export { translate, interpolate, type Lang, type MessageKey } from "./translate";
export { formatDate, formatDay, pickLang } from "./format";
export { plural } from "./plural";
export { en } from "./en";
export { it } from "./it";
