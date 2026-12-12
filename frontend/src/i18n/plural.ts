import type { TranslateFn } from "./context";
import type { MessageKey } from "./translate";

/** "{count} players" / "1 player": picks `${key}.one` for 1 and `${key}.other` otherwise. */
export function plural(t: TranslateFn, key: string, n: number): string {
  return t(`${key}.${n === 1 ? "one" : "other"}` as MessageKey, { count: n });
}
