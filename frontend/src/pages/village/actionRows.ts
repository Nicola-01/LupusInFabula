import type { S } from "@/api/types";
import { actorsOf, buildReplay, newlyAnointed } from "@/pages/replay/buildReplay";
import { mergePairs } from "./logKey";

type Log = S["LogEntryResponse"];

/** One line of the actions panel. type null = only "was blocked", for a blocked player with no action of their own that night. type STAKE = died at the stake (not a log row: read from the players' deaths). type ANOINTED = anointed by the plague's contagion in a day (not a log row: read from the replay; actors [name]). also: the second target of a merged SWAP or CHARM. landedOn, outcome, seen: the log's private fields (empty for the rows that are not log rows). */
export type ActionRow = {
  round: number;
  night: boolean;
  actors: string[];
  type: Log["type"] | "STAKE" | "ANOINTED" | null;
  target: string | null;
  wolf: boolean | null;
  blocked: boolean;
  also: string[];
  landedOn: string | null;
  outcome: Log["outcome"];
  seen: string[] | null;
};

/** The rows every player reads, the same for everybody (face-down card): the day's rows, and the night's anointing without who did it (actors empty, so InsightsPanel prints "X anointed"). Every other night row is dropped. Returns new rows, the input is not mutated. */
export function publicRows(rows: ActionRow[]): ActionRow[] {
  return rows.flatMap((row): ActionRow[] => {
    if (!row.night) return [row];
    if (row.type === "PLAGUE" && row.target !== null && !row.blocked && row.outcome === null) return [{ ...row, actors: [], wolf: null, also: [], landedOn: null, seen: null }];
    return [];
  });
}

/** One printed line: a row, with the people it is about when it is a public plague event (equal neighbours share a line). */
export type PanelLine = { row: ActionRow; event: "anointed" | "plagued" | null; names: string[] };

/** The lines of one phase: "A is anointed", "B is anointed" in a row become one line with both names. */
export function panelLines(rows: ActionRow[]): PanelLine[] {
  const lines: PanelLine[] = [];
  for (const row of rows) {
    // a plague with a public target: anointed (night, no actor) or dead of the plague (day); an ANOINTED row is the contagion
    const plague = row.type === "PLAGUE" && row.target !== null && (!row.night || row.actors.length === 0);
    const event = row.type === "ANOINTED" || (plague && row.night) ? "anointed" : plague ? "plagued" : null;
    const names = plague && row.target !== null ? [row.target] : row.actors;
    const last = lines.at(-1);
    const plain = (r: ActionRow) => !r.blocked && r.wolf === null && r.outcome === null && r.landedOn === null;
    if (event && last?.event === event && plain(row) && plain(last.row)) last.names.push(...names);
    else lines.push({ row, event, names: [...names] });
  }
  return lines;
}

/** Every power used that the viewer may read (the server filters the log), with the private answers and blocks merged in. Votes are left out. */
export function actionRows(logs: Log[], { insights, blocked }: S["InsightsResponse"], players: S["GamePlayerResponse"][] = []): ActionRow[] {
  const toRow = ({ log, actors, also }: { log: Log; actors: string[]; also: string[] }): ActionRow => {
    // players get seenWolf null in the log: their answer is in the insights
    const answer = insights.find((ins) => ins.round === log.round && ins.type === log.type && ins.target === log.target && actors.includes(ins.player));
    return {
      round: log.round,
      night: log.phase === "NIGHT",
      actors,
      type: log.type,
      // LAST_CHANCE logs repeat the carpenter as target: the row shows only who was saved
      target: log.type === "LAST_CHANCE" ? null : (log.target ?? null),
      wolf: log.seenWolf ?? answer?.wolf ?? null,
      blocked: log.blocked === true,
      also,
      landedOn: log.landedOn ?? null,
      outcome: log.outcome ?? null,
      seen: log.seen ?? null,
    };
  };
  const logRows = (list: Log[]) => mergePairs(list.map((log) => ({ log, actors: actorsOf(log) }))).map(toRow);
  // a player who died of an EXTRA PLAGUE or REVENGE of the same round is not a stake death
  const diedOfExtra = (round: number, username: string) =>
    logs.some((log) => log.round === round && log.subphase === "EXTRA" && (log.type === "PLAGUE" || log.type === "REVENGE") && log.target === username);
  const stakes = players.flatMap((p): ActionRow[] =>
    p.deathSubphase === "EXTRA" && p.deathRound !== null && !diedOfExtra(p.deathRound, p.username)
      ? [{ round: p.deathRound, night: false, actors: [p.username], type: "STAKE", target: null, wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null }]
      : [],
  );
  // the day's contagion: one row per player newly anointed in a day step (the night ones have their log row)
  const steps = buildReplay(logs, players);
  const anointed = (extra: boolean): ActionRow[] =>
    steps.flatMap((step, i) =>
      step.subphase !== "NIGHT" && (step.subphase === "EXTRA") === extra
        ? newlyAnointed(players, steps, i).map((name): ActionRow => ({ round: step.round, night: false, actors: [name], type: "ANOINTED", target: null, wolf: null, blocked: false, also: [], landedOn: null, outcome: null, seen: null }))
        : [],
    );
  // order inside a day: normal logs, the contagion, the stake deaths, then the EXTRA logs and their contagion (Sam's revenge comes after his stake)
  const rows: ActionRow[] = [
    ...logRows(logs.filter((log) => log.type !== "VOTE" && log.subphase !== "EXTRA")),
    ...anointed(false),
    ...stakes,
    ...logRows(logs.filter((log) => log.type !== "VOTE" && log.subphase === "EXTRA")),
    ...anointed(true),
  ];
  for (const b of blocked) {
    // the ban badge goes on the player's own action line, as the master sees it
    const own = rows.filter((r) => r.night && r.round === b.round && r.type !== null && r.actors.includes(b.player));
    if (own.length > 0) {
      own.forEach((r) => (r.blocked = true));
      continue;
    }
    const shown = logs.some((log) => log.type === "BLOCK" && log.round === b.round && log.target === b.player);
    if (!shown) rows.push({ round: b.round, night: true, actors: [b.player], type: null, target: null, wolf: null, blocked: true, also: [], landedOn: null, outcome: null, seen: null });
  }
  // newest phase first; stable sort: rows keep their order within the same round and phase
  return rows.sort((a, b) => b.round - a.round || Number(a.night) - Number(b.night));
}
