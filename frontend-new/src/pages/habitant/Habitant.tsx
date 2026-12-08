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

// decks need a login: mounted only when the session is known to be logged in
function PublicDecks({ username }: { username: string }) {
  const decks = useGet<S["DeckResponse"][]>(`/user/${encodeURIComponent(username)}/deck`, true);

  if (decks.error) return <ErrorNote message={decks.error} />;
  if (!decks.data) return <Skeleton className="h-24 w-full" />;
  return <DeckList decks={decks.data} />;
}

export function Habitant() {
  const { t } = useI18n();
  const { username = "" } = useParams();
  const { session } = useSession();
  const profile = useGet<S["ProfileResponse"]>(`/user/${encodeURIComponent(username)}`, true);
  const friends = useGet<S["FriendResponse"][]>("/user/me/friend", !!session);
  const [busy, setBusy] = useState(false);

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

      <Tabs defaultValue="games">
        <TabsList className={tabListClass}>
          <TabsTrigger value="games" className={tabTriggerClass}>{t("habitant.tabs.games")}</TabsTrigger>
          <TabsTrigger value="decks" className={tabTriggerClass}>{t("habitant.tabs.decks")}</TabsTrigger>
        </TabsList>
        <TabsContent value="games" className="mt-6">
          <PlayerHistory username={username} />
        </TabsContent>
        <TabsContent value="decks" className="mt-6">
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
