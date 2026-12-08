import type { ReactNode } from "react";
import type { S } from "@/api/types";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import { tabListClass, tabTriggerClass } from "@/pages/habitant/Section";
import { DeckPanel } from "./DeckPanel";
import { InsightsPanel } from "./InsightsPanel";
import { PlayersTable } from "./PlayersTable";

// Profile folder tabs, tighter so five fit in the side column; the row scrolls when they don't.
const TAB = cn(tabTriggerClass, "px-3 text-sm");

/**
 * Players, Deck, Private (only with insights) and Master (only with commands).
 * Used in the mobile bottom sheet and the desktop side column: the parent sets the height,
 * each tab scrolls inside it.
 */
export function Secondary({
  deck,
  insights,
  players,
  me,
  isMaster,
  commands,
}: {
  deck: Record<string, number>;
  insights: S["InsightsResponse"] | null;
  players: S["GamePlayerResponse"][];
  me?: string;
  isMaster: boolean;
  commands?: ReactNode;
}) {
  const { t } = useI18n();
  const defaultTab = isMaster && commands ? "master" : "players";

  return (
    <Tabs defaultValue={defaultTab} className="flex h-full min-h-0 flex-col gap-3">
      <TabsList className={tabListClass}>
        <TabsTrigger value="players" className={TAB}>{t("game.tab.players")}</TabsTrigger>
        <TabsTrigger value="deck" className={TAB}>{t("game.tab.deck")}</TabsTrigger>
        {insights && <TabsTrigger value="private" className={TAB}>{t("game.tab.private")}</TabsTrigger>}
        {commands && <TabsTrigger value="master" className={TAB}>{t("game.tab.master")}</TabsTrigger>}
      </TabsList>

      <TabsContent value="players" className="min-h-0 overflow-y-auto">
        <PlayersTable players={players} me={me} />
      </TabsContent>
      <TabsContent value="deck" className="min-h-0 overflow-y-auto">
        <DeckPanel deck={deck} />
      </TabsContent>
      {insights && (
        <TabsContent value="private" className="min-h-0 overflow-y-auto">
          <InsightsPanel data={insights} />
        </TabsContent>
      )}
      {commands && (
        <TabsContent value="master" className="min-h-0 overflow-y-auto">
          {commands}
        </TabsContent>
      )}
    </Tabs>
  );
}
