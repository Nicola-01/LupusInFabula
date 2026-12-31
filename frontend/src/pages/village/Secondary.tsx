import { useId, useState, type ReactNode } from "react";
import type { S } from "@/api/types";
import { cn } from "@/lib/utils";
import { plural, useI18n } from "@/i18n";
import { actionRows } from "./actionRows";
import { DeckPanel } from "./DeckPanel";
import { InsightsPanel } from "./InsightsPanel";
import { PlayersTable } from "./PlayersTable";

/** One ledger section: a Cinzel title button with a chevron and an optional count; the body folds with a height animation (grid rows 0fr <-> 1fr). */
function Section({ title, count, open, onToggle, children }: { title: string; count?: string; open: boolean; onToggle: () => void; children: ReactNode }) {
  const id = useId();
  return (
    <section className="py-3 first:pt-0 last:pb-0">
      <h3>
        <button
          type="button"
          aria-expanded={open}
          aria-controls={id}
          onClick={onToggle}
          className="flex w-full cursor-pointer items-baseline gap-2 text-left font-lf-heading text-lg font-semibold text-lf-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lf-brass"
        >
          <i className={cn("fas fa-chevron-right text-xs text-lf-ink2 transition-transform duration-300 motion-reduce:transition-none", open && "rotate-90")} aria-hidden="true" />
          <span className="flex-1">{title}</span>
          {count && <span className="font-lf-body text-sm font-normal text-lf-ink2">{count}</span>}
        </button>
      </h3>
      <div
        id={id}
        inert={!open}
        className={cn("grid transition-[grid-template-rows] duration-300 ease-out motion-reduce:transition-none", open ? "grid-rows-[1fr]" : "grid-rows-[0fr]")}
      >
        <div className="min-h-0 overflow-hidden">
          <div className="pt-3">{children}</div>
        </div>
      </div>
    </section>
  );
}

/**
 * Master (only with commands), Players, Deck and Actions (only with insights) as stacked collapsible sections.
 * Used in the mobile bottom sheet and the desktop side column: the parent sets the max height, the whole list scrolls inside it.
 */
export function Secondary({
  deck,
  insights,
  logs,
  players,
  allPlayers,
  me,
  commands,
  covered = false,
}: {
  deck: Record<string, number>;
  insights: S["InsightsResponse"] | null;
  logs: S["LogEntryResponse"][];
  players: S["GamePlayerResponse"][];
  /** the full, un-rewound players: the actions need the whole game, the past step's `players` is rewound */
  allPlayers: S["GamePlayerResponse"][];
  me?: string;
  /** Kept for callers: the master section is shown whenever `commands` is set. */
  isMaster: boolean;
  commands?: ReactNode;
  /** the viewer's own card is face down: hide the roles in the players list */
  covered?: boolean;
}) {
  const { t } = useI18n();
  const deckTotal = Object.values(deck).reduce((sum, n) => sum + n, 0);
  // accordion: only Actions starts open, and opening one section folds the others
  const [openIds, setOpenIds] = useState<string[]>(["private"]);
  const rows = insights ? actionRows(logs, insights, allPlayers) : null;
  const toggle = (id: string) => setOpenIds((cur) => (cur.includes(id) ? [] : [id]));
  const sec = (id: string) => ({ open: openIds.includes(id), onToggle: () => toggle(id) });

  return (
    <div className="flex h-full min-h-0 flex-col overflow-y-auto divide-y divide-lf-brass">
      {commands && (
        <Section title={t("game.tab.master")} {...sec("master")}>
          {commands}
        </Section>
      )}
      <Section
        title={t("game.tab.players")}
        {...sec("players")}
        count={t("game.players.aliveOf", {
          alive: players.filter((p) => !p.dead).length,
          total: players.length,
        })}
      >
        <PlayersTable players={players} me={me} covered={covered} />
      </Section>
      <Section title={t("game.tab.deck")} {...sec("deck")} count={plural(t, "game.deck.cards", deckTotal)}>
        <DeckPanel deck={deck} />
      </Section>
      {rows && (
        <Section title={t("game.tab.private")} {...sec("private")} count={covered ? undefined : String(rows.length)}>
          {/* card face down: no actions and no count, they would tell the role */}
          {covered ? <p className="text-lf-ink2">{t("game.insights.covered")}</p> : <InsightsPanel rows={rows} />}
        </Section>
      )}
    </div>
  );
}
