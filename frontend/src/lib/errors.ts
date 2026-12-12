import { ApiError } from "@/api/client";
import type { TranslateFn } from "@/i18n";

/** Text for a failed request: the server's message for API errors, the generic network text otherwise. */
export function errorText(e: unknown, t: TranslateFn): string {
  return e instanceof ApiError ? e.message : t("common.error.network");
}
