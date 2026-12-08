import { useCallback, useEffect, useState } from "react";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { useI18n } from "@/i18n";
import { errorText } from "@/lib/errors";
import type { Role } from "./helpers";

export type NewGameData = {
  roles: Role[];
  settings: S["SettingResponse"][];
  friends: S["FriendResponse"][];
  decks: S["DeckResponse"][];
};

/** Loads the four lists of the wizard in parallel. `reloadDecks` refreshes only the saved decks. */
export function useNewGameData(enabled: boolean) {
  const { t } = useI18n();
  const [data, setData] = useState<NewGameData | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!enabled) return;
    Promise.all([
      api.get<S["RolesByTypeResponse"]>("/api/rules/roles"),
      api.get<S["SettingResponse"][]>("/game/settings"),
      api.get<S["FriendResponse"][]>("/user/me/friend"),
      api.get<S["DeckResponse"][]>("/user/me/deck"),
    ])
      .then(([r, settings, friends, decks]) =>
        setData({ roles: Object.values(r.roles).flat(), settings, friends, decks }),
      )
      .catch((e: unknown) => setError(errorText(e, t)));
  }, [enabled, t]);

  const reloadDecks = useCallback(async () => {
    const decks = await api.get<S["DeckResponse"][]>("/user/me/deck");
    setData((prev) => (prev ? { ...prev, decks } : prev));
  }, []);

  return { data, error, reloadDecks };
}
