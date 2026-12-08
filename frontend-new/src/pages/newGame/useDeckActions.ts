import { useCallback } from "react";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { errorText } from "@/lib/errors";
import { nonZero, type Counts } from "./helpers";

/** Save and delete the user's role presets (decks). Each call reloads the list and reports the outcome with a toast. */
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

  const deleteDeck = useCallback(
    async (id: string) => {
      try {
        await api.del(`/user/me/deck/${id}`);
        toast.success(t("newGame.presets.deleted"));
        await reloadDecks();
      } catch (e) {
        toast.error(errorText(e, t));
      }
    },
    [reloadDecks, t],
  );

  return { saveDeck, deleteDeck };
}
