import { useMemo } from "react";
import { formatDate as formatDateFor, useI18n, type MessageKey } from "@/i18n";
import type { S } from "@/api/types";
type Role = S["RoleResponse"]["name"];
type Winner = NonNullable<S["GameStatusResponse"]["winner"]>;
type Subphase = S["GameStatusResponse"]["subphase"];
type ActionType = S["LogEntryResponse"]["type"];
type Faction = "GOOD" | "EVIL" | "VICTORY_STEALER" | "NEUTRAL";
type Setting = "MASTER_FREE" | "ILLUSIONIST_BLOCK" | "LARGER_ROLE_NUMBER" | "DORKY_SEEN_AS_WOLF" | "WOLVES_KNOW_DORKY" | "TIE_WOLVES_WIN";

/** Enum labels in the current language. Use it in components: `const { roleLabel } = useLabels();` */
export function useLabels() {
  const { t, lang } = useI18n();
  return useMemo(
    () => ({
      subphaseLabel: {
        NIGHT: t("subphase.NIGHT"),
        VOTE: t("subphase.VOTE"),
        BALLOT_1: t("subphase.BALLOT_1"),
        BALLOT_2: t("subphase.BALLOT_2"),
        EXTRA: t("subphase.EXTRA"),
      } satisfies Record<Subphase, string>,
      winnerLabel: {
        FARMERS: t("winner.FARMERS"),
        WOLVES: t("winner.WOLVES"),
        HAMSTER: t("winner.HAMSTER"),
        JESTER: t("winner.JESTER"),
        VULTURE: t("winner.VULTURE"),
        HANGMAN: t("winner.HANGMAN"),
        PIPER: t("winner.PIPER"),
        GAMBLER: t("winner.GAMBLER"),
        DRAW: t("winner.DRAW"),
      } satisfies Record<Winner, string>,
      actionLabel: {
        VOTE: t("action.VOTE"),
        MAUL: t("action.MAUL"),
        INVESTIGATE: t("action.INVESTIGATE"),
        PROTECT: t("action.PROTECT"),
        SHOT: t("action.SHOT"),
        RAGE: t("action.RAGE"),
        POINT: t("action.POINT"),
        EXPLORE: t("action.EXPLORE"),
        BLOCK: t("action.BLOCK"),
        PLAGUE: t("action.PLAGUE"),
        LOOK: t("action.LOOK"),
        REVENGE: t("action.REVENGE"),
        LAST_CHANCE: t("action.LAST_CHANCE"),
        BLOWUP: t("action.BLOWUP"),
        SLEEP: t("action.SLEEP"),
        WATCH: t("action.WATCH"),
        TRACK: t("action.TRACK"),
        VISIT: t("action.VISIT"),
        SWAP: t("action.SWAP"),
        INVITE: t("action.INVITE"),
        DISGUISE: t("action.DISGUISE"),
        SCAVENGE: t("action.SCAVENGE"),
        CHARM: t("action.CHARM"),
        BET: t("action.BET"),
      } satisfies Record<ActionType, string>,
      verbLabel: {
        VOTE: t("verb.VOTE"),
        MAUL: t("verb.MAUL"),
        INVESTIGATE: t("verb.INVESTIGATE"),
        PROTECT: t("verb.PROTECT"),
        SHOT: t("verb.SHOT"),
        RAGE: t("verb.RAGE"),
        POINT: t("verb.POINT"),
        EXPLORE: t("verb.EXPLORE"),
        BLOCK: t("verb.BLOCK"),
        PLAGUE: t("verb.PLAGUE"),
        LOOK: t("verb.LOOK"),
        REVENGE: t("verb.REVENGE"),
        LAST_CHANCE: t("verb.LAST_CHANCE"),
        BLOWUP: t("verb.BLOWUP"),
        SLEEP: t("verb.SLEEP"),
        WATCH: t("verb.WATCH"),
        TRACK: t("verb.TRACK"),
        VISIT: t("verb.VISIT"),
        SWAP: t("verb.SWAP"),
        INVITE: t("verb.INVITE"),
        DISGUISE: t("verb.DISGUISE"),
        SCAVENGE: t("verb.SCAVENGE"),
        CHARM: t("verb.CHARM"),
        BET: t("verb.BET"),
      } satisfies Record<ActionType, string>,
      factionLabel: {
        GOOD: t("faction.GOOD"),
        EVIL: t("faction.EVIL"),
        VICTORY_STEALER: t("faction.VICTORY_STEALER"),
        NEUTRAL: t("faction.NEUTRAL"),
      } satisfies Record<Faction, string>,
      settingLabel: {
        MASTER_FREE: t("setting.MASTER_FREE"),
        ILLUSIONIST_BLOCK: t("setting.ILLUSIONIST_BLOCK"),
        LARGER_ROLE_NUMBER: t("setting.LARGER_ROLE_NUMBER"),
        DORKY_SEEN_AS_WOLF: t("setting.DORKY_SEEN_AS_WOLF"),
        WOLVES_KNOW_DORKY: t("setting.WOLVES_KNOW_DORKY"),
        TIE_WOLVES_WIN: t("setting.TIE_WOLVES_WIN"),
      } satisfies Record<Setting, string>,
      /** "Night 2" or "Day 2 – Ballot 1" (or the Italian name) */
      stepTitle: (subphase: Subphase, round: number) =>
        subphase === "NIGHT"
          ? t("game.title.night", { round })
          : t("game.title.day", { round, subphase: t(`subphase.${subphase}` as MessageKey) }),
      /** "PLAGUE_SPREADER" -> "Plague spreader" (or the Italian name) */
      roleLabel: (r: Role | string) => t(`role.${r}` as MessageKey),
      formatDate: (iso: string | null | undefined) => formatDateFor(iso, lang),
    }),
    [t, lang],
  );
}
