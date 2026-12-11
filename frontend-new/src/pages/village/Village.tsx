import { Activity, useCallback, useEffect, useRef, useState, type ReactNode } from "react";
import { Link, useParams } from "react-router";
import { api, ApiError } from "@/api/client";
import type { S } from "@/api/types";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { Skeleton } from "@/components/ui/skeleton";
import { useI18n } from "@/i18n";
import { useGamePhaseTheme } from "@/lib/theme";
import { buildReplay, playersAt, tablePhase } from "@/pages/replay/buildReplay";
import { useSession } from "@/session";
import { UserColorsProvider } from "@/components/lupus";
import { Board, RoundHeader } from "./Board";
import { MasterCommands } from "./MasterCommands";
import { MyCard } from "./MyCard";
import { PlayOutcome } from "./PlayOutcome";
import { ActionBar, SubmitButton } from "./play/ActionBar";
import { isVoteSubphase, onlyMyVote, voteArrows, voteCounts, type Votes } from "./play/playState";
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
  village: S["VillageResponse"];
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

/** The bottom bar of the page, always last in the column: it sticks to the bottom of the screen. */
function ActionDock({ children }: { children: ReactNode }) {
  return (
    <div className="sticky bottom-0 z-30 -mx-4 flex flex-col gap-2 border-t-[3px] border-double border-lf-brass bg-lf-paper px-4 py-3">
      {children}
    </div>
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
  onDraftVotes,
  onPlayed,
  footer,
}: {
  publicId: string;
  status: S["GameStatusResponse"];
  players: S["GamePlayerResponse"][];
  me?: string;
  options: Options;
  masterFree: boolean;
  onDraftVotes?: (votes: Votes) => void;
  onPlayed: (result: Play) => void;
  footer: (play: PlayApi) => ReactNode;
}) {
  const play = usePlay({ publicId, options, masterFree, onDraftVotes, onPlayed });
  return (
    <>
      <RoundHeader status={status} />
      <Board
        status={status}
        players={players}
        me={me}
        play={{
          actors: play.actors,
          targets: play.targets,
          selected: play.selected.actor,
          arrows: play.arrows,
          counts: play.counts,
          onTap: play.tap,
        }}
      />
      <ActionBar play={play} options={options} masterFree={masterFree} />
      {footer(play)}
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
  // index of the past step shown on the table, null = now
  const [at, setAt] = useState<number | null>(null);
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
      const [village, status, players, configuration, logs, insights, actions] = await Promise.all([
        api.get<S["VillageResponse"]>(`/api/village/${publicId}`),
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
      setData({ village, status, players, configuration, logs, insights, actions });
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

  const { village, status, players, configuration, insights, actions } = data;
  const isMaster = village.isMaster;
  const masterFree = status.settings.includes("MASTER_FREE");
  const canPlay = actions !== null;
  const winner = status.winner;
  const isVoteSub = isVoteSubphase(status.subphase);
  const liveVotes = isVoteSub ? (votes ?? {}) : {};
  const myRole = players.find((p) => p.username === me)?.role ?? null;
  const playing = actions && !winner ? (masterFree ? onlyMyVote(actions, me) : actions) : null;

  // only the master's own draft is shared live, and only when the master votes
  const onDraftVotes =
    isMaster && !masterFree
      ? (v: Votes) => {
          setVotes(v);
          sendVotes(v);
        }
      : undefined;

  const commands: ReactNode =
    (isMaster || (masterFree && canPlay)) ? (
      <MasterCommands publicId={publicId} status={status} isMaster={isMaster} canPlay={canPlay} onDone={load} />
    ) : undefined;

  const details = (
    <Secondary
      deck={configuration.deck}
      insights={insights}
      players={shown !== null ? playersAt(players, steps, shown) : players}
      me={me}
      isMaster={isMaster}
      commands={commands}
    />
  );

  const sheet = wide ? null : (
    <Sheet open={sheetOpen} onOpenChange={setSheetOpen}>
      <SheetTrigger asChild>
        <Button variant="outline" className="min-h-11 w-full">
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
      {!winner && myRole && <MyCard role={myRole} />}
    </>
  );

  // the page's one sticky bar: the submit button (when you can play) and the details sheet (phones)
  const bottom = (submit?: ReactNode) => (
    <>
      {extras}
      {(submit || sheet) && (
        <ActionDock>
          {submit}
          {sheet}
        </ActionDock>
      )}
    </>
  );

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
              <TheEnd
                status={status}
                players={players}
                onWatch={() => {
                  setAt(0);
                  window.scrollTo({ top: 0, behavior: "smooth" });
                }}
              />
              <Board status={status} players={players} me={me} />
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
              onDraftVotes={onDraftVotes}
              onPlayed={(result) => {
                setLastResult(result);
                load();
              }}
              footer={(play) => bottom(<SubmitButton play={play} options={playing} />)}
            />
          ) : (
            <>
              <RoundHeader status={status} />
              <Board
                status={status}
                players={players}
                me={me}
                play={isVoteSub ? { arrows: voteArrows(liveVotes), counts: voteCounts(liveVotes) } : {}}
              />
            </>
          )}

          {!playing && bottom()}
          </div>
          </Activity>
        </div>

        {wide && (
          <aside
            className="lf-paper sticky top-24 flex h-[calc(100vh-7rem)] flex-col p-4"
            aria-label={t("game.detailsLabel")}
          >
            {details}
          </aside>
        )}
      </div>
    </div>
    </UserColorsProvider>
  );
}
