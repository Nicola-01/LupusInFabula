import { useCallback } from "react";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { errorText } from "@/lib/errors";
import { nonZero, type Counts } from "./helpers";

/** Save the user's role presets (decks). Saving reloads the list and reports the outcome with a toast. Deleting lives in the profile. */
export function useDeckActions(reloadDecks: () => Promise<void>) {
  const { t } = useI18n();
  const saveDeck = useCallback(
    async (name: string, counts: Counts, players: number) => {
      try {
        await api.post<S["DeckResponse"]>("/user/me/deck", {
          name,
          roles: nonZero(counts),
          ...(players > 0 ? { players } : {}),
        } satisfies S["DeckRequest"]);
        toast.success(t("newGame.presets.saved"));
        await reloadDecks();
        return true;
      } catch (e) {
        toast.error(errorText(e, t));
        return false;
      }
    },
    [reloadDecks, t],
  );

  return { saveDeck };
}
