import { useId, useState, type ReactNode } from "react";
import type { S } from "@/api/types";
import { cn } from "@/lib/utils";
import { plural, useI18n } from "@/i18n";
import { actionRows, publicRows } from "./actionRows";
import { DeckPanel } from "./DeckPanel";
import { InsightsPanel } from "./InsightsPanel";
import { PlayersTable } from "./PlayersTable";
import { RoleNotes } from "./RoleNotes";
import type { Note } from "./roleNotes";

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
  notes = [],
  onFlip,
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
  /** the viewer's private role notes, above the actions (hidden when the card is face down) */
  notes?: Note[];
  /** turns the viewer's card; given only in the mobile drawer, where the card is out of reach */
  onFlip?: () => void;
}) {
  const { t } = useI18n();
  const deckTotal = Object.values(deck).reduce((sum, n) => sum + n, 0);
  // accordion: only Actions starts open, and opening one section folds the others
  const [openIds, setOpenIds] = useState<string[]>(["private"]);
  const allRows = insights ? actionRows(logs, insights, allPlayers) : null;
  // card face down: only the rows everybody reads, so the screen does not hint at the role
  const rows = allRows && covered ? publicRows(allRows) : allRows;
  const toggle = (id: string) => setOpenIds((cur) => (cur.includes(id) ? [] : [id]));
  const sec = (id: string) => ({ open: openIds.includes(id), onToggle: () => toggle(id) });

  return (
    <div className="lf-scroll flex h-full min-h-0 flex-col overflow-y-auto divide-y divide-lf-brass pr-2 pb-4">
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
        <Section title={t("game.tab.private")} {...sec("private")} count={String(rows.length)}>
          {onFlip ? (
            <button
              type="button"
              onClick={onFlip}
              className="mb-4 flex min-h-11 w-full cursor-pointer items-center gap-3 rounded-md bg-lf-hl px-3 py-2 text-left transition-[scale,background-color] duration-150 hover:bg-lf-brass/35 active:scale-[.97] active:bg-lf-brass/45 motion-reduce:transition-none motion-reduce:active:scale-100 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-lf-brass"
            >
              <i key={covered ? "eye" : "eye-slash"} className={cn("lf-turn-over fas w-5 text-center text-lg text-lf-ink2", covered ? "fa-eye" : "fa-eye-slash")} aria-hidden="true" />
              <span key={covered ? "down" : "up"} className="lf-write-in min-w-0 flex-1">
                <span className="block font-lf-heading text-sm font-bold text-lf-ink">{t(covered ? "game.card.show" : "game.card.hide")}</span>
                <span className="block text-pretty text-sm text-lf-ink2">{t(covered ? "game.card.showHint" : "game.card.hideHint")}</span>
              </span>
            </button>
          ) : (
            covered && <p className="mb-4 text-pretty text-sm text-lf-ink2">{t("game.insights.covered")}</p>
          )}
          {!covered && <RoleNotes notes={notes} />}
          <InsightsPanel rows={rows} />
        </Section>
      )}
    </div>
  );
}
