import type { ReactNode } from "react";
import type { S } from "@/api/types";
import { plural, useI18n } from "@/i18n";
import { DeckPanel } from "./DeckPanel";
import { InsightsPanel } from "./InsightsPanel";
import { PlayersTable } from "./PlayersTable";

/** One ledger section: a Cinzel title, an optional count on the right, and a chevron that folds it. */
function Section({ title, count, children, open = true, name }: { title: string; count?: string; children: ReactNode; open?: boolean; name?: string }) {
  return (
    <details open={open} name={name} className="lf-fold group py-3 first:pt-0 last:pb-0">
      <summary className="flex cursor-pointer list-none items-baseline gap-2 font-lf-heading text-lg font-semibold text-lf-ink [&::-webkit-details-marker]:hidden focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lf-brass">
        <i className="fas fa-chevron-right text-xs text-lf-ink2 transition-transform group-open:rotate-90 motion-reduce:transition-none" aria-hidden="true" />
        <span className="flex-1">{title}</span>
        {count && <span className="font-lf-body text-sm font-normal text-lf-ink2">{count}</span>}
      </summary>
      <div className="pt-3">{children}</div>
    </details>
  );
}

/**
 * Master (only with commands), Players, Deck and Private (only with insights) as stacked collapsible sections.
 * Used in the mobile bottom sheet and the desktop side column: the parent sets the max height, the whole list scrolls inside it.
 */
export function Secondary({
  deck,
  insights,
  players,
  me,
  commands,
  accordion = false,
}: {
  deck: Record<string, number>;
  insights: S["InsightsResponse"] | null;
  players: S["GamePlayerResponse"][];
  me?: string;
  /** Kept for callers: the master section is shown whenever `commands` is set. */
  isMaster: boolean;
  commands?: ReactNode;
  /** phone drawer: sections start folded except Private, and opening one folds the others */
  accordion?: boolean;
}) {
  const { t } = useI18n();
  const deckTotal = Object.values(deck).reduce((sum, n) => sum + n, 0);
  const group = accordion ? "secondary" : undefined;

  return (
    <div className="flex h-full min-h-0 flex-col overflow-y-auto divide-y divide-lf-brass">
      {commands && (
        <Section title={t("game.tab.master")} open={!accordion} name={group}>
          {commands}
        </Section>
      )}
      <Section
        title={t("game.tab.players")}
        open={!accordion}
        name={group}
        count={t("game.players.aliveOf", {
          alive: players.filter((p) => !p.dead).length,
          total: players.length,
        })}
      >
        <PlayersTable players={players} me={me} />
      </Section>
      <Section title={t("game.tab.deck")} open={!accordion} name={group} count={plural(t, "game.deck.cards", deckTotal)}>
        <DeckPanel deck={deck} />
      </Section>
      {insights && (
        <Section title={t("game.tab.private")} name={group} count={String(insights.insights.length + insights.blocked.length)}>
          <InsightsPanel data={insights} />
        </Section>
      )}
    </div>
  );
}
