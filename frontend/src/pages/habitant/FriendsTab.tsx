import { useEffect, useState } from "react";
import { Link } from "react-router";
import { Check, Trash2, UserPlus } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Match, UserToken } from "@/components/lupus";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Skeleton } from "@/components/ui/skeleton";
import { useGet } from "@/lib/useGet";
import { errorText } from "@/lib/errors";
import { ErrorNote, Section } from "@/pages/habitant/Section";
import { formatDay, useI18n } from "@/i18n";

/** Friend list with remove, and a debounced player search to add friends. */
export function FriendsTab({ me }: { me: string }) {
  const { t, lang } = useI18n();
  const friends = useGet<S["FriendResponse"][]>("/user/me/friend", true);

  const friendNames = new Set(friends.data?.map((f) => f.username));

  async function removeFriend(username: string) {
    try {
      await api.del("/user/me/friend", { username });
      friends.reload();
    } catch (e) {
      toast.error(errorText(e, t));
    }
  }

  return (
    <div className="flex flex-col gap-6">
      <Section title={t("habitant.friends.addTitle")}>
        <PlayerSearch me={me} friendNames={friendNames} onAdded={friends.reload} />
      </Section>

      <Section title={t("habitant.friends.title")}>
        {friends.data ? (
          friends.data.length === 0 ? (
            <p className="italic text-lf-ink2">{t("habitant.friends.empty")}</p>
          ) : (
            <ul
              aria-label={t("habitant.friends.listLabel")}
              tabIndex={0}
              className="flex max-h-96 flex-col gap-2 overflow-y-auto pr-1 focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-lf-focus"
            >
              {friends.data.map((f) => (
                <li key={f.username} className="flex items-center gap-3 border border-lf-brass bg-lf-hl p-2.5">
                  <UserToken username={f.username} size="sm" color={f.color} />
                  <div className="min-w-0 flex-1">
                    <Link to={`/habitant/${f.username}`} className="block font-lf-heading font-bold break-all underline-offset-4 hover:underline">
                      {f.username}
                    </Link>
                    <p className="text-sm text-lf-ink2">
                      {t("habitant.friends.meta", { count: f.commonGames, date: formatDay(f.since, lang) })}
                    </p>
                  </div>
                  <Button variant="outline" size="sm" aria-label={t("habitant.friends.removeAria", { name: f.username })} onClick={() => removeFriend(f.username)}>
                    <Trash2 /> {t("habitant.friends.remove")}
                  </Button>
                </li>
              ))}
            </ul>
          )
        ) : (
          <Skeleton className="h-24 w-full" />
        )}
      </Section>
    </div>
  );
}

function PlayerSearch({ me, friendNames, onAdded }: { me: string; friendNames: Set<string>; onAdded: () => void }) {
  const { t } = useI18n();
  const [query, setQuery] = useState("");
  const [debounced, setDebounced] = useState("");
  const results = useGet<S["PlayerSearchResponse"][]>(
    `/user/search/${encodeURIComponent(debounced)}`,
    debounced.length > 0,
  );

  useEffect(() => {
    const t = setTimeout(() => setDebounced(query.trim()), 300);
    return () => clearTimeout(t);
  }, [query]);

  const found = results.data?.filter((p) => p.username !== me) ?? [];

  async function addFriend(username: string) {
    try {
      await api.post("/user/me/friend", { username });
      toast.success(t("habitant.friend.addedToast", { name: username }));
      onAdded();
    } catch (e) {
      toast.error(errorText(e, t));
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <Label htmlFor="search" className="font-lf-heading">{t("habitant.friends.searchLabel")}</Label>
      <Input
        id="search"
        type="search"
        placeholder={t("habitant.friends.searchPlaceholder")}
        value={query}
        onChange={(e) => setQuery(e.target.value)}
      />
      {debounced.length > 0 && results.error && <ErrorNote message={t("habitant.friends.searchFailed")} />}
      {debounced.length > 0 && results.data && (
        <ul aria-label={t("habitant.friends.foundLabel")} tabIndex={0} className="flex max-h-80 flex-col gap-2 overflow-y-auto pr-1 focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-lf-focus">
          {found.length === 0 && <li className="italic text-lf-ink2">{t("habitant.friends.noneFound")}</li>}
          {found.map((p) => (
              <li key={p.username} className="flex items-center gap-3 border border-lf-brass bg-lf-hl p-2.5">
                <UserToken username={p.username} size="sm" color={p.color} />
                <div className="flex min-w-0 flex-1 flex-wrap items-center gap-2">
                  <Link to={`/habitant/${p.username}`} className="font-lf-heading font-bold break-all underline-offset-4 hover:underline">
                    <Match text={p.username} query={debounced} />
                  </Link>
                  {p.currentGame && (
                    <Badge variant="secondary">
                      <Link to={`/village/${p.currentGame}`}>{t("habitant.friends.inGame")}</Link>
                    </Badge>
                  )}
                </div>
                {friendNames.has(p.username) ? (
                  <span className="inline-flex items-center gap-1 text-sm text-lf-ink2">
                    <Check className="size-4" aria-hidden="true" /> {t("habitant.friends.friend")}
                  </span>
                ) : (
                  <Button size="sm" variant="outline" aria-label={t("habitant.friends.addAria", { name: p.username })} onClick={() => addFriend(p.username)}>
                    <UserPlus /> {t("habitant.friends.add")}
                  </Button>
                )}
              </li>
            ))}
        </ul>
      )}
    </div>
  );
}
