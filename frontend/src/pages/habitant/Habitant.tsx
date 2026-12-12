import { useState } from "react";
import { Link, Navigate, useParams } from "react-router";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useSession } from "@/session";
import { useGet } from "@/lib/useGet";
import { useI18n } from "@/i18n";
import { DeckList } from "./DeckList";
import { PlayerHistory } from "./PlayerHistory";
import { ProfileHeader } from "./ProfileHeader";
import { ErrorNote, tabListClass, tabTriggerClass } from "./Section";
import { errorText } from "@/lib/errors";
import { cn } from "@/lib/utils";

// decks need a login: mounted only when the session is known to be logged in
function PublicDecks({ username }: { username: string }) {
  const { t } = useI18n();
  const decks = useGet<S["DeckResponse"][]>(`/user/${encodeURIComponent(username)}/deck`, true);

  // saves a copy of another player's deck into my own decks
  async function copy(d: S["DeckResponse"]) {
    try {
      await api.post("/user/me/deck", { name: d.name, players: d.players, roles: d.roles } satisfies S["DeckRequest"]);
      toast.success(t("habitant.decks.copied", { name: d.name }));
    } catch (e) {
      toast.error(errorText(e, t));
    }
  }

  if (decks.error) return <ErrorNote message={decks.error} />;
  if (!decks.data) return <Skeleton className="h-24 w-full" />;
  return <DeckList decks={decks.data} onCopy={copy} />;
}

export function Habitant() {
  const { t } = useI18n();
  const { username = "" } = useParams();
  const { session } = useSession();
  const profile = useGet<S["ProfileResponse"]>(`/user/${encodeURIComponent(username)}`, true);
  const friends = useGet<S["FriendResponse"][]>("/user/me/friend", !!session);
  const [busy, setBusy] = useState(false);
  const [tab, setTab] = useState("games");
  const [dir, setDir] = useState<1 | -1>(1);
  const TABS = ["games", "decks"];

  if (session && username === session.user.username) {
    return <Navigate to="/habitant/me" replace />;
  }

  const isFriend = friends.data?.some((f) => f.username === username) ?? false;

  async function toggleFriend() {
    setBusy(true);
    try {
      if (isFriend) {
        await api.del("/user/me/friend", { username });
        toast.success(t("habitant.friend.removedToast", { name: username }));
      } else {
        await api.post("/user/me/friend", { username });
        toast.success(t("habitant.friend.addedToast", { name: username }));
      }
      friends.reload();
    } catch (e) {
      toast.error(errorText(e, t));
    } finally {
      setBusy(false);
    }
  }

  if (profile.status === 404) {
    return (
      <div className="flex flex-col items-center gap-4 py-12 text-center">
        <h1 className="font-lf-title text-3xl">{t("habitant.profile.notFound")}</h1>
        <Button asChild variant="outline">
          <Link to="/">{t("habitant.profile.backHome")}</Link>
        </Button>
      </div>
    );
  }
  if (profile.error) return <ErrorNote message={profile.error} />;
  if (!profile.data) return <Skeleton className="h-32 w-full" />;

  return (
    <div className="flex flex-col gap-6">
      <ProfileHeader username={profile.data.username} registeredOn={profile.data.registeredOn} color={profile.data.color}>
        {session &&
          (friends.data ? (
            <Button
              variant={isFriend ? "outline" : "default"}
              className="sm:ml-auto"
              disabled={busy}
              onClick={toggleFriend}
            >
              {isFriend ? t("habitant.friend.remove") : t("habitant.friend.add")}
            </Button>
          ) : friends.error ? null : (
            <Skeleton className="h-9 w-40" />
          ))}
      </ProfileHeader>

      <Tabs
        className="overflow-x-hidden"
        value={tab}
        onValueChange={(v) => {
          setDir(TABS.indexOf(v) >= TABS.indexOf(tab) ? 1 : -1);
          setTab(v);
        }}
      >
        <TabsList className={tabListClass}>
          <TabsTrigger value="games" className={tabTriggerClass}>{t("habitant.tabs.games")}</TabsTrigger>
          <TabsTrigger value="decks" className={tabTriggerClass}>{t("habitant.tabs.decks")}</TabsTrigger>
        </TabsList>
        <TabsContent
          value="games"
          forceMount
          className={cn(
            "mt-6 data-[state=inactive]:hidden motion-safe:animate-in motion-safe:fade-in duration-200 ease-out",
            dir === 1 ? "motion-safe:slide-in-from-right-4" : "motion-safe:slide-in-from-left-4",
          )}
        >
          <PlayerHistory username={username} />
        </TabsContent>
        <TabsContent
          value="decks"
          forceMount
          className={cn(
            "mt-6 data-[state=inactive]:hidden motion-safe:animate-in motion-safe:fade-in duration-200 ease-out",
            dir === 1 ? "motion-safe:slide-in-from-right-4" : "motion-safe:slide-in-from-left-4",
          )}
        >
          {session === undefined ? (
            <Skeleton className="h-24 w-full" />
          ) : session === null ? (
            <p className="italic text-lf-ink2">{t("habitant.profile.logInForDecks")}</p>
          ) : (
            <PublicDecks username={username} />
          )}
        </TabsContent>
      </Tabs>
    </div>
  );
}
