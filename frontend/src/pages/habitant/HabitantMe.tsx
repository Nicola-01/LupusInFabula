import { useState } from "react";
import { Navigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Skeleton } from "@/components/ui/skeleton";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useGet } from "@/lib/useGet";
import { useSession } from "@/session";
import { DeckList } from "@/pages/habitant/DeckList";
import { EditDeckDialog } from "@/pages/habitant/EditDeckDialog";
import { PlayerHistory } from "@/pages/habitant/PlayerHistory";
import { FriendsTab } from "@/pages/habitant/FriendsTab";
import { AccountTab } from "@/pages/habitant/AccountTab";
import { ColorPopover } from "@/pages/habitant/ColorPopover";
import { ProfileHeader } from "@/pages/habitant/ProfileHeader";
import { ErrorNote, Section, tabListClass, tabTriggerClass } from "@/pages/habitant/Section";
import { errorText } from "@/lib/errors";
import { cn } from "@/lib/utils";
import { useI18n } from "@/i18n";

const TABS = ["games", "friends", "decks", "account"] as const;
type Tab = (typeof TABS)[number];

export function HabitantMe() {
  const { t } = useI18n();
  const { session } = useSession();
  const profile = useGet<S["ProfileResponse"]>("/user/me", session != null);
  // the open tab lives in ?tab= so a reload or a shared link keeps it
  const [params, setParams] = useSearchParams();
  const param = params.get("tab");
  const tab: Tab = TABS.includes(param as Tab) ? (param as Tab) : "games";
  // slide direction of the tab switch: right when moving forward in TABS, left when going back
  const [dir, setDir] = useState<1 | -1>(1);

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

      <Tabs
        className="overflow-x-hidden"
        value={tab}
        onValueChange={(v) => {
          setDir(TABS.findIndex((x) => x === v) >= TABS.findIndex((x) => x === tab) ? 1 : -1);
          setParams(
            (p) => {
              p.set("tab", v);
              return p;
            },
            { replace: true },
          );
        }}
      >
        <TabsList className={tabListClass}>
          <TabsTrigger value="games" className={tabTriggerClass}>{t("habitant.tabs.games")}</TabsTrigger>
          <TabsTrigger value="friends" className={tabTriggerClass}>{t("habitant.tabs.friends")}</TabsTrigger>
          <TabsTrigger value="decks" className={tabTriggerClass}>{t("habitant.tabs.decks")}</TabsTrigger>
          <TabsTrigger value="account" className={tabTriggerClass}>{t("habitant.tabs.account")}</TabsTrigger>
        </TabsList>

        <TabsContent value="games" forceMount className={cn(
            "mt-6 data-[state=inactive]:hidden motion-safe:animate-in motion-safe:fade-in duration-200 ease-out",
            dir === 1 ? "motion-safe:slide-in-from-right-4" : "motion-safe:slide-in-from-left-4",
          )}>
          {me && <PlayerHistory username={me.username} />}
        </TabsContent>

        <TabsContent value="friends" forceMount className={cn(
            "mt-6 data-[state=inactive]:hidden motion-safe:animate-in motion-safe:fade-in duration-200 ease-out",
            dir === 1 ? "motion-safe:slide-in-from-right-4" : "motion-safe:slide-in-from-left-4",
          )}>
          {me && <FriendsTab me={me.username} />}
        </TabsContent>

        <TabsContent value="decks" forceMount className={cn(
            "mt-6 data-[state=inactive]:hidden motion-safe:animate-in motion-safe:fade-in duration-200 ease-out",
            dir === 1 ? "motion-safe:slide-in-from-right-4" : "motion-safe:slide-in-from-left-4",
          )}>
          <MyDecks />
        </TabsContent>

        <TabsContent value="account" forceMount className={cn(
            "mt-6 data-[state=inactive]:hidden motion-safe:animate-in motion-safe:fade-in duration-200 ease-out",
            dir === 1 ? "motion-safe:slide-in-from-right-4" : "motion-safe:slide-in-from-left-4",
          )}>
          {me ? <AccountTab profile={me} onSaved={profile.reload} /> : <Skeleton className="h-64 w-full" />}
        </TabsContent>
      </Tabs>
    </div>
  );
}

function MyDecks() {
  const { t } = useI18n();
  const decks = useGet<S["DeckResponse"][]>("/user/me/deck", true);
  const [editing, setEditing] = useState<S["DeckResponse"] | "new" | null>(null);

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
  return (
    <>
      <Section title={t("habitant.decks.title")}>
        <p className="text-sm text-lf-ink2">{t(decks.data.length === 0 ? "habitant.decks.emptyHint" : "habitant.decks.hint")}</p>
        <DeckList decks={decks.data} onDelete={deleteDeck} onEdit={setEditing} onNew={() => setEditing("new")} />
      </Section>
      <EditDeckDialog deck={editing} onClose={() => setEditing(null)} onSaved={decks.reload} />
    </>
  );
}
