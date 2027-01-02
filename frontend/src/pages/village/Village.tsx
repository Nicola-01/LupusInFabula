import { Activity, useCallback, useEffect, useRef, useState, type ReactNode } from "react";
import { createPortal, flushSync } from "react-dom";
import { Link, useParams, useSearchParams } from "react-router";
import { api, ApiError } from "@/api/client";
import type { S } from "@/api/types";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { Skeleton } from "@/components/ui/skeleton";
import { useI18n } from "@/i18n";
import { useGamePhaseTheme } from "@/lib/theme";
import { useNow } from "@/lib/useNow";
import { buildReplay, plagueVictims, playersAt, stepArrows, tablePhase } from "@/pages/replay/buildReplay";
import { useSession } from "@/session";
import { UserColorsProvider } from "@/components/lupus";
import { Board, RoundHeader } from "./Board";
import { MasterCommands } from "./MasterCommands";
import { MyCard } from "./MyCard";
import { PlayOutcome } from "./PlayOutcome";
import { stepResult } from "./stepResult";
import { roleNotes } from "./roleNotes";
import { nightScene, seatMarks, type SeatMark } from "./table/nightScene";
import { ActionBar, SubmitButton } from "./play/ActionBar";
import { instruction } from "./play/instruction";
import { InstructionBar } from "./InstructionBar";
import { AttackBar } from "./AttackBar";
import type { PackDraft } from "./play/packState";
import type { ActionRequest } from "./play/playState";
import { inCallOrder } from "./play/masterCalls";
import {
  alreadyConfirmed,
  isVoteSubphase,
  plagueTargets,
  yesterdayTarget,
  onlyMyVote,
  pendingArrows,
  voteArrows,
  voteCounts,
  type Votes,
} from "./play/playState";
import { usePlay, type PlayApi } from "./play/usePlay";
import { PastStep } from "./PastStep";
import { Secondary } from "./Secondary";
import { Storyline } from "./Storyline";
import { TheEnd } from "./TheEnd";
import { useGameSocket } from "./useGameSocket";
import { useWide } from "./useWide";

type Options = S["ActionsResponse"];
type Play = S["PlayResponse"];
type Data = {
  status: S["GameStatusResponse"];
  players: S["GamePlayerResponse"][];
  configuration: S["ConfigurationResponse"];
  logs: S["LogEntryResponse"][];
  insights: S["InsightsResponse"] | null;
  actions: Options | null;
  marks: S["MarksResponse"];
};

/** Spectators get 401/403 on the actions and insights endpoints: "can't play", not an error. */
const cantPlay = (e: unknown) => {
  if (e instanceof ApiError && (e.status === 401 || e.status === 403)) return null;
  throw e;
};

/**
 * The play form is remounted when this changes: a new step, or other entries to act on (the picks are kept by entry index).
 * Not by the entries in a vote: the table would be rebuilt and every arrow would grow again; usePlay drops the stale votes there.
 */
const formKey = (o: Options) =>
  `${o.round}-${o.subphase}-${isVoteSubphase(o.subphase) ? "" : JSON.stringify(o.actions.map((a) => [a.type, a.actors, a.targets]))}`;

function Skeletons() {
  return (
    <div className="space-y-6">
      <Skeleton className="h-40 w-full" />
      <div className="grid gap-6 lg:grid-cols-[3fr_2fr]">
        <Skeleton className="h-96 w-full" />
        <Skeleton className="h-96 w-full" />
      </div>
    </div>
  );
}

/** The action strip. Desktop: a framed strip under the side panel. Phones: just the submit button, floating at the bottom-right (bottom-6 = main's py-6, so it does not jump at the end of the page). */
function ActionDock({ floating = false, children }: { floating?: boolean; children: ReactNode }) {
  return floating ? (
    <div className="pointer-events-none sticky bottom-6 z-30 flex justify-end">
      <div className="pointer-events-auto rounded-md bg-lf-paper shadow-lg ring-2 ring-lf-brass ring-offset-2 ring-offset-lf-paper">{children}</div>
    </div>
  ) : (
    <div className="lf-paper flex flex-col gap-2 p-3">{children}</div>
  );
}

/** The play form of one round/subphase: header, the instruction line, the table you tap on, the action bar, then `footer`. Remounted when formKey changes. */
function PlayBoard({
  publicId,
  status,
  players,
  me,
  options,
  masterFree,
  live,
  onDraftVotes,
  mateDrafts,
  sendPack,
  sendActions,
  connected,
  onPlayed,
  footer,
  covered,
  corner,
  victims,
  marks,
  logs,
}: {
  publicId: string;
  status: S["GameStatusResponse"];
  players: S["GamePlayerResponse"][];
  me?: string;
  options: Options;
  masterFree: boolean;
  live: Votes;
  onDraftVotes?: (votes: Votes) => void;
  mateDrafts?: Record<string, PackDraft>;
  sendPack: (draft: PackDraft) => void;
  sendActions: (actions: ActionRequest[]) => void;
  connected: boolean;
  onPlayed: (result: Play) => void;
  footer: (play: PlayApi, sent: boolean) => ReactNode;
  covered: boolean;
  corner?: ReactNode;
  victims: Set<string>;
  marks: Record<string, SeatMark>;
  logs: S["LogEntryResponse"][];
}) {
  const { t } = useI18n();
  // card face down: the night hints (glow, targets, arrows, attack choice) would tell the role, so the table is read only; votes are public
  const hidden = covered && !isVoteSubphase(options.subphase);
  const play = usePlay({ publicId, options, masterFree, me, hidden, mateDrafts, onDraftVotes, onPlayed });
  // MASTER_FREE: the pack mates see your draft live. A string, so it is sent only when it changes (a new object at each render) and again after a re-connection
  const draft = play.packOn ? JSON.stringify(play.myDraft) : null;
  useEffect(() => {
    if (connected && draft !== null) sendPack(JSON.parse(draft) as PackDraft);
  }, [connected, draft, sendPack]);
  // with a master, the players see live the actions they may read in the log (the server filters them per viewer)
  const actionsDraft = !masterFree && !play.isVote ? JSON.stringify(play.draftActions) : null;
  useEffect(() => {
    if (connected && actionsDraft !== null) sendActions(JSON.parse(actionsDraft) as ActionRequest[]);
  }, [connected, actionsDraft, sendActions]);
  // MASTER_FREE: the others' confirmed votes (WebSocket) under your own draft (a null draft does not hide your confirmed vote; theirs are faint)
  const drafted = Object.fromEntries(Object.entries(play.votes).filter(([, t]) => t !== null));
  const all = masterFree && play.isVote ? { ...live, ...drafted } : null;
  // in a vote every votable player shows a count, 0 included
  const counts = { ...(play.isVote ? Object.fromEntries((play.targets ?? []).map((t) => [t, 0])) : {}), ...(all ? voteCounts(all) : play.counts) };
  const confirmed = masterFree && (play.packOn ? play.packConfirmed : alreadyConfirmed(options, live, me));
  // MASTER_FREE, confirmed: your own rows are drawn by the scene (with their arrows), so only the others' pending arrows stay here
  const ownScene = masterFree && confirmed && !play.isVote && !play.packOn
    ? nightScene(options.pending.filter((p) => p.sender === me).map((p) => ({ type: p.type, actor: p.actor, actors: [p.actor], target: p.target })))
    : undefined;
  const arrows = all
    ? voteArrows(all).map((a) => (a.from === me ? a : { ...a, faint: true }))
    : masterFree && !play.packOn ? [...pendingArrows(options, me), ...(confirmed ? [] : play.arrows)] : play.arrows;
  // MASTER_FREE: your own choice is shown under the table once sent, and the yesterday reminder while you still choose
  const yesterday = masterFree && !hidden && !confirmed ? yesterdayTarget(options, logs, me, players) : null;
  // card face down: the label only says whether something was sent (for the pack, by the wolf who attacks), so it is the same for everybody
  const sent = hidden ? !!play.pack?.leadConfirmed || options.pending.some((p) => p.sender === me) : confirmed;
  const dead = players.find((p) => p.username === me)?.dead ?? false;
  const line = masterFree
    ? instruction({
        dead,
        night: status.subphase === "NIGHT",
        hidden,
        isVote: play.isVote,
        canVote: play.canVote,
        confirmed,
        pack: play.pack && {
          step: play.pack.step,
          missing: play.pack.missing,
          targets: play.pack.targets,
          double: play.pack.attack === "RAGE",
          isLead: play.pack.isLead,
          lead: play.pack.lead,
          waiting: play.packWaiting,
        },
        hasActions: play.hasActions,
        activeType: play.activeType,
        count: play.activeCount,
        plagueReport: play.plagueReport,
      })
    : null;
  // a day plague: the masks take the reports, the line says so (unless it already does)
  const plague = plagueTargets(options, me, masterFree, players.filter((p) => !p.dead).length);
  const hasPlague = Object.keys(plague).length > 0;
  const base = line ? t(line.key, line.params) : (play.hint ?? "");
  const text = [base, hasPlague && line?.key !== "instruction.plagueReport" && t("instruction.plagueReport")].filter(Boolean).join(" ");
  return (
    <>
      <RoundHeader status={status} />
      {/* the line that says what to do, right above the table; the master's hint uses it too (tone act) */}
      <InstructionBar text={text} tone={line?.tone ?? "act"} icon={hidden ? "fa-id-card" : undefined} dead={dead} />
      {(play.attacks.length > 1 || play.changeWolf) && !hidden && (
        <AttackBar
          wolf={play.pack?.actor ?? null}
          attacks={play.attacks}
          attack={play.pack?.attack ?? null}
          suggestedBy={play.attackBy}
          locked={play.attackLocked}
          onChoose={play.chooseAttack}
          onChangeWolf={play.changeWolf}
        />
      )}
      <Board
        status={status}
        players={players}
        me={me}
        covered={covered}
        corner={corner}
        victims={victims}
        marks={marks}
        play={{
          ...(hidden
            ? {}
            : {
                actors: play.actors,
                targets: play.targets,
                tappable: play.tappable,
                selected: play.selected.actor,
                arrows,
                scene: ownScene,
                counts,
                // once a non-pack action is confirmed its numbers go away (the pack keeps them while it may change its mind)
                numbered: confirmed && !play.packOn ? undefined : play.numbered,
                // the pack may change its mind after confirming: its seats stay tappable
                onTap: confirmed && !play.packOn ? undefined : play.tap,
              }),
          plague: hasPlague
            ? {
                targets: plague,
                sending: play.sending,
                onReport: (username) => void play.sendPlague(plague[username].index, plague[username].actor, username),
              }
            : undefined,
        }}
      />
      {masterFree && !hidden && !confirmed && play.stayHome && (
        <div className="flex justify-center">
          <Button type="button" variant={play.stayHome.chosen ? "default" : "outline"} aria-pressed={play.stayHome.chosen} className="min-h-11" onClick={play.stayHome.toggle}>
            <i className="fas fa-home" aria-hidden="true" />
            {t("game.bar.stayHome")}
          </Button>
        </div>
      )}
      {yesterday !== null && <p className="text-center text-sm text-lf-ink2">{t("game.bar.yesterday", { name: yesterday })}</p>}
      <ActionBar play={play} options={play.formOptions} masterFree={masterFree} players={players} />
      {footer(play, sent)}
    </>
  );
}

export function Village() {
  const { publicId = "" } = useParams();
  const { session } = useSession();
  const { t } = useI18n();
  const wide = useWide();
  const me = session?.user.username;

  const [data, setData] = useState<Data | null>(null);
  const [notFound, setNotFound] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [draft, setDraft] = useState<{ key: string; votes: Votes } | null>(null);
  // the pack mates' live drafts, of one night
  const [packDrafts, setPackDrafts] = useState<{ round: number; bySender: Record<string, PackDraft> }>({ round: 0, bySender: {} });
  // the master's live night or extra rows as this viewer may read them, of one round/subphase
  const [liveActions, setLiveActions] = useState<{ key: string; logs: S["LogEntryResponse"][] } | null>(null);
  const [sheetOpen, setSheetOpen] = useState(false);
  // the desktop slot under the side panel where the action strip goes (see bottom)
  const [dockSlot, setDockSlot] = useState<HTMLDivElement | null>(null);
  // index of the past step shown on the table, null = now; kept in the URL (?step=N, 1-based) so a reload stays on it
  const [params, setParams] = useSearchParams();
  const [at, setAtState] = useState<number | null>(() => {
    const n = Number(params.get("step"));
    return Number.isInteger(n) && n >= 1 ? n - 1 : null;
  });
  const setAt = (i: number | null) => {
    // the table glides to its new place (view-transition-name in table.css); plain update without support or with reduced motion
    if (document.startViewTransition && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      document.startViewTransition(() => flushSync(() => setAtState(i)));
    } else {
      setAtState(i);
    }
    setParams(
      (p) => {
        if (i === null) p.delete("step");
        else p.set("step", String(i + 1));
        return p;
      },
      { replace: true },
    );
  };
  // the player's own role card, face up or down (see MyCard)
  const [cardUp, setCardUp] = useState(false);
  // loads can overlap (your own POST, a WebSocket update): each gets a number, and an older response never replaces a newer one
  const loadSeq = useRef(0);
  const appliedSeq = useRef(0);
  const mounted = useRef(true);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);

  const round = data?.status.round;
  const subphase = data?.status.subphase;
  // a vote draft belongs to one round/subphase: the draft of another one is ignored
  const phaseKey = `${round}-${subphase}`;
  const votes = draft?.key === phaseKey ? draft.votes : null;
  const setVotes = (next: Votes) => setDraft({ key: phaseKey, votes: next });
  const liveLogs = liveActions?.key === phaseKey ? liveActions.logs : [];

  const load = useCallback(async () => {
    const seq = ++loadSeq.current;
    try {
      const [status, players, configuration, logs, insights, actions, marks] = await Promise.all([
        api.get<S["GameStatusResponse"]>(`/game/status/${publicId}`),
        api.get<S["GamePlayerResponse"][]>(`/game/players/${publicId}`),
        api.get<S["ConfigurationResponse"]>(`/game/configuration/${publicId}`),
        api.get<S["LogEntryResponse"][]>(`/game/logs/${publicId}`),
        session
          ? api.get<S["InsightsResponse"]>(`/game/insights/${publicId}`).catch(cantPlay)
          : null,
        session
          ? api.get<S["ActionsResponse"]>(`/game/actions/${publicId}`).catch(cantPlay)
          : null,
        // a backend without the new roles has no marks endpoint; a missing game is told by /game/status
        api.get<S["MarksResponse"]>(`/game/marks/${publicId}`).catch((e: unknown) => {
          if (e instanceof ApiError && e.status === 404) return { marks: [], pointsNeeded: null };
          throw e;
        }),
      ]);
      if (!mounted.current || seq < appliedSeq.current) return;
      appliedSeq.current = seq;
      setData({ status, players, configuration, logs, insights, actions, marks });
      setLoadError(null);
    } catch (e) {
      if (!mounted.current) return;
      if (e instanceof ApiError && e.status === 404) setNotFound(true);
      else setLoadError(e instanceof Error ? e.message : String(e));
    }
  }, [publicId, session]);

  useEffect(() => {
    load();
  }, [load]);

  const { sendVotes, sendPack, sendActions, connected } = useGameSocket(publicId, {
    onUpdate: () => {
      load();
    },
    onVotes: setVotes,
    onPack: (round, sender, pack) =>
      setPackDrafts((prev) => ({ round, bySender: { ...(prev.round === round ? prev.bySender : {}), [sender]: pack } })),
    onActions: (round, subphase, logs) => setLiveActions({ key: `${round}-${subphase}`, logs }),
  });

  const steps = data ? buildReplay(data.logs, data.players, data.status.round) : [];
  const victims = plagueVictims(data?.logs ?? []);
  // an index past the end (after a reload with fewer steps) means "now"
  const shown = at !== null && at < steps.length ? at : null;
  // the page theme follows the step shown in the storyline
  useGamePhaseTheme(shown !== null ? tablePhase(steps[shown].subphase) : (data?.status.phase ?? null));
  const now = useNow(10_000);
  // a game over for more than 3 minutes is closed: no master commands (the backend should refuse them too, frontend-issues.md 17)
  const closed = data?.status.winner != null && data.status.endedAt != null && now - Date.parse(data.status.endedAt) > 3 * 60_000;

  if (notFound) {
    return (
      <div className="space-y-4">
        <h1 className="font-lf-title text-3xl font-bold">{t("game.notFound")}</h1>
        <Button asChild variant="outline">
          <Link to="/">{t("game.backHome")}</Link>
        </Button>
      </div>
    );
  }

  if (!data) {
    return loadError ? (
      <Alert variant="destructive">
        <AlertDescription>{loadError}</AlertDescription>
      </Alert>
    ) : (
      <Skeletons />
    );
  }

  const { status, players, configuration, insights, actions } = data;
  // the seat marks and the private role notes the server sent (an empty list when the backend has none)
  const table = seatMarks(data.marks.marks, data.marks.pointsNeeded, players);
  const notes = roleNotes(data.marks.marks, data.marks.pointsNeeded, players, me);
  // anonymous: me is undefined, so never the master
  const isMaster = status.master === me;
  const masterFree = status.settings.includes("MASTER_FREE");
  const canPlay = actions !== null;
  const winner = status.winner;
  const isVoteSub = isVoteSubphase(status.subphase);
  const liveVotes = isVoteSub ? (votes ?? {}) : {};
  const myRole = players.find((p) => p.username === me)?.role ?? null;
  const playing = actions && !winner ? (masterFree ? onlyMyVote(actions, me) : inCallOrder(actions, t)) : null;
  // your card face down = every card on the table face down (someone may be looking at your screen)
  const covered = !winner && myRole !== null && !cardUp;
  const result = stepResult(status, players, data.logs, insights);

  // only the master's own draft is shared live, and only when the master votes
  const onDraftVotes =
    isMaster && !masterFree
      ? (v: Votes) => {
          setVotes(v);
          sendVotes(v);
        }
      : undefined;

  // the Master tab is for the master only; in MASTER_FREE the seated players get just the TIMEOUT button, under the card
  const commands: ReactNode = isMaster && !closed ? (
    <MasterCommands publicId={publicId} status={status} isMaster canPlay={canPlay} onDone={load} />
  ) : undefined;

  const details = (
    <Secondary
      deck={configuration.deck}
      insights={insights}
      logs={data.logs}
      players={shown !== null ? playersAt(players, steps, shown) : players}
      allPlayers={players}
      me={me}
      isMaster={isMaster}
      commands={commands}
      covered={covered}
      notes={notes}
      onFlip={!wide && !winner && myRole ? () => setCardUp((v) => !v) : undefined}
    />
  );

  const sheet = wide ? null : (
    <Sheet open={sheetOpen} onOpenChange={setSheetOpen}>
      <SheetTrigger asChild>
        <Button variant="outline" size="sm" className="gap-1.5 rounded-full border-2 border-lf-brass bg-lf-paper/90 px-3 shadow-md">
          <i className="fas fa-info-circle" aria-hidden="true" />
          {t("game.details")}
        </Button>
      </SheetTrigger>
      <SheetContent side="bottom" className="max-h-[85vh] overflow-y-auto">
        <SheetHeader>
          <SheetTitle>{t("game.details")}</SheetTitle>
          <SheetDescription className="sr-only">{t("game.detailsLabel")}</SheetDescription>
        </SheetHeader>
        <div className="h-[60vh] pr-2 pl-4">{details}</div>
      </SheetContent>
    </Sheet>
  );

  const extras = (
    <>
      {!winner && myRole && <MyCard role={myRole} up={cardUp} onToggle={() => setCardUp((v) => !v)} />}
      {!isMaster && masterFree && canPlay && (
        <MasterCommands publicId={publicId} status={status} isMaster={false} canPlay onDone={load} />
      )}
    </>
  );

  // the action strip: the submit button (when you can play); on desktop it goes under the side panel, through a portal; on phones it floats at the bottom-right
  const bottom = (submit?: ReactNode) => {
    const dock = submit && <ActionDock floating={!wide}>{submit}</ActionDock>;
    return (
      <>
        {extras}
        {wide && dockSlot ? dock && createPortal(dock, dockSlot) : dock}
      </>
    );
  };

  // colours of the players, for the tokens on the table
  const colorMap = Object.fromEntries(players.map((p) => [p.username, p.color]));

  return (
    <UserColorsProvider value={colorMap}>
    <div className="space-y-4">
      {!connected && <p className="text-sm text-muted-foreground">{t("game.connectionLost")}</p>}

      {loadError && (
        <Alert variant="destructive">
          <AlertDescription>{loadError}</AlertDescription>
        </Alert>
      )}

      <div className="lg:grid lg:grid-cols-[minmax(0,1fr)_340px] lg:items-start lg:gap-6">
        <div className="flex min-w-0 flex-col gap-4">
          {steps.length > 0 && <Storyline steps={steps} at={shown} onSelect={setAt} nowLabel={winner ? t("game.story.end") : undefined} now={{ phase: status.phase, round: status.round }} />}
          {shown !== null && <PastStep steps={steps} at={shown} players={players} me={me} covered={covered} marks={data.marks} />}
          {/* Activity, not display:none: the play state survives, and the table re-runs its effects when shown again (see useCarriedLook) */}
          <Activity mode={shown !== null ? "hidden" : "visible"}>
          <div className="flex flex-col gap-4">
          <PlayOutcome result={result} covered={covered} />

          {winner ? (
            <>
              <TheEnd status={status} players={players} canRepeat={!!session} />
              <Board status={status} players={players} me={me} corner={sheet} victims={victims} marks={table} />
            </>
          ) : playing ? (
            <PlayBoard
              key={formKey(playing)}
              publicId={publicId}
              status={status}
              players={players}
              me={me}
              options={playing}
              masterFree={masterFree}
              covered={covered}
              victims={victims}
              marks={table}
              logs={data.logs}
              live={liveVotes}
              onDraftVotes={onDraftVotes}
              mateDrafts={packDrafts.round === status.round && status.subphase === "NIGHT" ? packDrafts.bySender : undefined}
              sendPack={sendPack}
              sendActions={sendActions}
              connected={connected}
              onPlayed={() => load()}
              corner={sheet}
              footer={(play, sent) => bottom(<SubmitButton play={play} options={play.formOptions} confirmed={sent} className={wide ? undefined : "w-auto px-6"} />)}
            />
          ) : (
            <>
              <RoundHeader status={status} />
              <Board
                status={status}
                players={players}
                me={me}
                covered={covered}
                corner={sheet}
                victims={victims}
                marks={table}
                play={isVoteSub ? { arrows: voteArrows(liveVotes), counts: voteCounts(liveVotes) } : status.subphase === "NIGHT" ? {
                  // a night is drawn from its log rows as a scene (GameTable hides it card face down)
                  scene: nightScene(liveLogs),
                } : {
                  arrows: stepArrows(liveLogs),
                }}
              />
            </>
          )}

          {!playing && bottom()}
          </div>
          </Activity>
        </div>

        {wide && (
          <div className="sticky top-24 flex h-[calc(100vh-7rem)] flex-col gap-4">
            <aside className="lf-paper flex min-h-0 flex-col p-4" aria-label={t("game.detailsLabel")}>
              {details}
            </aside>
            {/* the action strip lands here on desktop (see bottom), pushed to the bottom of the screen */}
            <div ref={setDockSlot} className="mt-auto shrink-0 empty:hidden" />
          </div>
        )}
      </div>
    </div>
    </UserColorsProvider>
  );
}
