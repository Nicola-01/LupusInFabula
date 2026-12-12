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
import { buildReplay, playersAt, tablePhase } from "@/pages/replay/buildReplay";
import { useSession } from "@/session";
import { UserColorsProvider } from "@/components/lupus";
import { Board, RoundHeader } from "./Board";
import { MasterCommands } from "./MasterCommands";
import { MyCard } from "./MyCard";
import { PlayOutcome } from "./PlayOutcome";
import { ActionBar, SubmitButton } from "./play/ActionBar";
import { alreadyConfirmed, isVoteSubphase, onlyMyVote, pendingArrows, voteArrows, voteCounts, type Votes } from "./play/playState";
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
};

/** Spectators get 401/403 on the actions and insights endpoints: "can't play", not an error. */
const cantPlay = (e: unknown) => {
  if (e instanceof ApiError && (e.status === 401 || e.status === 403)) return null;
  throw e;
};

/** Changes whenever the entries the player can act on change: the play form is remounted then. */
const optionsFingerprint = (o: Options) =>
  JSON.stringify(o.actions.map((a) => [a.type, a.actors, a.targets]));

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

/** The play form of one round/subphase: header, the table you tap on, the action bar, then `footer`. Remounted when the options change. */
function PlayBoard({
  publicId,
  status,
  players,
  me,
  options,
  masterFree,
  live,
  onDraftVotes,
  onPlayed,
  footer,
  covered,
  corner,
}: {
  publicId: string;
  status: S["GameStatusResponse"];
  players: S["GamePlayerResponse"][];
  me?: string;
  options: Options;
  masterFree: boolean;
  live: Votes;
  onDraftVotes?: (votes: Votes) => void;
  onPlayed: (result: Play) => void;
  footer: (play: PlayApi, confirmed: boolean) => ReactNode;
  covered: boolean;
  corner?: ReactNode;
}) {
  const play = usePlay({ publicId, options, masterFree, onDraftVotes, onPlayed });
  // MASTER_FREE: the others' confirmed votes (WebSocket) under your own draft, and the pack mates' confirmations at night
  // MASTER_FREE: the others' confirmed votes (WebSocket) under your own draft (a null draft does not hide your confirmed vote; theirs are faint), and the pack mates' confirmations at night
  const drafted = Object.fromEntries(Object.entries(play.votes).filter(([, t]) => t !== null));
  const all = masterFree && play.isVote ? { ...live, ...drafted } : null;
  const arrows = all
    ? voteArrows(all).map((a) => (a.from === me ? a : { ...a, faint: true }))
    : masterFree ? [...pendingArrows(options, me), ...play.arrows] : play.arrows;
  // in a vote every votable player shows a count, 0 included
  const counts = { ...(play.isVote ? Object.fromEntries((play.targets ?? []).map((t) => [t, 0])) : {}), ...(all ? voteCounts(all) : play.counts) };
  const confirmed = masterFree && alreadyConfirmed(options, live, me);
  return (
    <>
      <RoundHeader status={status} />
      <Board
        status={status}
        players={players}
        me={me}
        covered={covered}
        corner={corner}
        play={{
          actors: play.actors,
          targets: play.targets,
          selected: play.selected.actor,
          arrows,
          counts,
          onTap: confirmed ? undefined : play.tap,
        }}
      />
      <ActionBar play={play} options={options} masterFree={masterFree} />
      {footer(play, confirmed)}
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
  const [lastResult, setLastResult] = useState<Play | null>(null);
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

  const load = useCallback(async () => {
    try {
      const [status, players, configuration, logs, insights, actions] = await Promise.all([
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
      ]);
      if (!mounted.current) return;
      setData({ status, players, configuration, logs, insights, actions });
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

  const { sendVotes, connected } = useGameSocket(publicId, {
    onUpdate: () => {
      load();
    },
    onVotes: setVotes,
  });

  const steps = data ? buildReplay(data.logs, data.players) : [];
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
  // anonymous: me is undefined, so never the master
  const isMaster = status.master === me;
  const masterFree = status.settings.includes("MASTER_FREE");
  const canPlay = actions !== null;
  const winner = status.winner;
  const isVoteSub = isVoteSubphase(status.subphase);
  const liveVotes = isVoteSub ? (votes ?? {}) : {};
  const myRole = players.find((p) => p.username === me)?.role ?? null;
  const playing = actions && !winner ? (masterFree ? onlyMyVote(actions, me) : actions) : null;
  // your card face down = every card on the table face down (someone may be looking at your screen)
  const covered = !winner && myRole !== null && !cardUp;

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
      players={shown !== null ? playersAt(players, steps, shown) : players}
      me={me}
      isMaster={isMaster}
      commands={commands}
      covered={covered}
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
        <div className="h-[60vh] px-1 pb-4">{details}</div>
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
          {shown !== null && <PastStep steps={steps} at={shown} players={players} me={me} />}
          {/* Activity, not display:none: the play state survives, and the table re-runs its effects when shown again (see useCarriedLook) */}
          <Activity mode={shown !== null ? "hidden" : "visible"}>
          <div className="flex flex-col gap-4">
          {lastResult && <PlayOutcome result={lastResult} onClose={() => setLastResult(null)} />}

          {winner ? (
            <>
              <TheEnd status={status} players={players} />
              <Board status={status} players={players} me={me} corner={sheet} />
            </>
          ) : playing ? (
            <PlayBoard
              key={`${playing.round}-${playing.subphase}-${optionsFingerprint(playing)}`}
              publicId={publicId}
              status={status}
              players={players}
              me={me}
              options={playing}
              masterFree={masterFree}
              covered={covered}
              live={liveVotes}
              onDraftVotes={onDraftVotes}
              onPlayed={(result) => {
                // MASTER_FREE: a confirmation that does not close the step returns the same state, nothing to report
                const moved = result.round !== playing.round || result.subphase !== playing.subphase;
                if (!masterFree || moved || result.deaths.length > 0 || result.winner) setLastResult(result);
                load();
              }}
              corner={sheet}
              footer={(play, confirmed) => bottom(<SubmitButton play={play} options={playing} confirmed={confirmed} className={wide ? undefined : "w-auto px-6"} />)}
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
                play={isVoteSub ?{ arrows: voteArrows(liveVotes), counts: voteCounts(liveVotes) } : {}}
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
