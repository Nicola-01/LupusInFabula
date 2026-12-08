import { Navigate } from "react-router";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Skeleton } from "@/components/ui/skeleton";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useGet } from "@/lib/useGet";
import { useSession } from "@/session";
import { DeckList } from "@/pages/habitant/DeckList";
import { PlayerHistory } from "@/pages/habitant/PlayerHistory";
import { FriendsTab } from "@/pages/habitant/FriendsTab";
import { AccountTab } from "@/pages/habitant/AccountTab";
import { ColorPopover } from "@/pages/habitant/ColorPopover";
import { ProfileHeader } from "@/pages/habitant/ProfileHeader";
import { ErrorNote, Section, tabListClass, tabTriggerClass } from "@/pages/habitant/Section";
import { errorText } from "@/lib/errors";
import { useI18n } from "@/i18n";

export function HabitantMe() {
  const { t } = useI18n();
  const { session } = useSession();
  const profile = useGet<S["ProfileResponse"]>("/user/me", session != null);

  if (session === undefined) return <Skeleton className="h-96 w-full" />;
  if (session === null) return <Navigate to="/login" replace />;

  const me = profile.data;
  return (
    <div className="flex flex-col gap-6">
      {me ? (
        <ProfileHeader
          username={me.username}
          registeredOn={me.registeredOn}
          email={me.email}
          color={me.color}
          token={<ColorPopover profile={me} onSaved={profile.reload} />}
        />
      ) : profile.error ? (
        <ErrorNote message={t("habitant.profile.unableToLoad")} />
      ) : (
        <Skeleton className="h-32 w-full" />
      )}

      <Tabs defaultValue="games">
        <TabsList className={tabListClass}>
          <TabsTrigger value="games" className={tabTriggerClass}>{t("habitant.tabs.games")}</TabsTrigger>
          <TabsTrigger value="friends" className={tabTriggerClass}>{t("habitant.tabs.friends")}</TabsTrigger>
          <TabsTrigger value="decks" className={tabTriggerClass}>{t("habitant.tabs.decks")}</TabsTrigger>
          <TabsTrigger value="account" className={tabTriggerClass}>{t("habitant.tabs.account")}</TabsTrigger>
        </TabsList>

        <TabsContent value="games" className="mt-6">
          {me && <PlayerHistory username={me.username} />}
        </TabsContent>

        <TabsContent value="friends" className="mt-6">
          {me && <FriendsTab me={me.username} />}
        </TabsContent>

        <TabsContent value="decks" className="mt-6">
          <MyDecks />
        </TabsContent>

        <TabsContent value="account" className="mt-6">
          {me ? <AccountTab profile={me} onSaved={profile.reload} /> : <Skeleton className="h-64 w-full" />}
        </TabsContent>
      </Tabs>
    </div>
  );
}

function MyDecks() {
  const { t } = useI18n();
  const decks = useGet<S["DeckResponse"][]>("/user/me/deck", true);

  async function deleteDeck(id: string) {
    try {
      await api.del("/user/me/deck/" + id);
      toast.success(t("habitant.decks.deleted"));
      decks.reload();
    } catch (e) {
      toast.error(errorText(e, t));
    }
  }

  if (decks.error) return <ErrorNote message={decks.error} />;
  if (!decks.data) return <Skeleton className="h-48 w-full" />;
  if (decks.data.length === 0) {
    return (
      <DeckList
        decks={[]}
        empty={
          <>
            <p className="max-w-sm text-sm text-lf-ink2">{t("habitant.decks.emptyHint")}</p>
          </>
        }
      />
    );
  }
  return (
    <Section title={t("habitant.decks.title")}>
      <p className="text-sm text-lf-ink2">{t("habitant.decks.hint")}</p>
      <DeckList decks={decks.data} onDelete={deleteDeck} />
    </Section>
  );
}
