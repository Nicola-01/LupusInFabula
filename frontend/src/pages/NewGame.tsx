import { useEffect, useRef, useState } from "react";
import { Navigate, useNavigate, useSearchParams } from "react-router";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Skeleton } from "@/components/ui/skeleton";
import { PageTitle, Panel } from "@/components/lupus";
import { useI18n, type MessageKey } from "@/i18n";
import { useSession } from "@/session";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { BottomBar } from "./newGame/BottomBar";
import { OptionsStep } from "./newGame/OptionsStep";
import { PlayersStep } from "./newGame/PlayersStep";
import { RolesStep } from "./newGame/RolesStep";
import { Stepper } from "./newGame/Stepper";
import { SummaryStep } from "./newGame/SummaryStep";
import { STEPS, buildCreateBody, parseStep, prefillFrom, stepProblem, toProblem, totalOf, withForced, type Counts, type Problem, type SettingName, type StepKey } from "./newGame/helpers";
import { useDeckActions } from "./newGame/useDeckActions";
import { useNewGameData } from "./newGame/useNewGameData";

const DEFAULT_MINUTES = 3;

/** Wizard to create a village: players, roles, options, summary. The step lives in ?step=. */
export function NewGame() {
  const { session, refresh } = useSession();
  const { t } = useI18n();
  const { settingLabel } = useLabels();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const { data, error: loadError, reloadDecks } = useNewGameData(!!session);
  const { saveDeck } = useDeckActions(reloadDecks);
  const from = params.get("from");
  const loggedIn = !!session;
  const [prefill, setPrefill] = useState<{ id: string; failed: boolean } | null>(null);
  const prefilling = !!from && prefill?.id !== from;

  const [players, setPlayers] = useState<string[]>([]);
  const [counts, setCounts] = useState<Counts>({});
  const [settings, setSettings] = useState<SettingName[]>([]);
  const [timerOn, setTimerOn] = useState(false);
  const [minutes, setMinutes] = useState(DEFAULT_MINUTES);
  const [submitting, setSubmitting] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  const [stuck, setStuck] = useState(false);
  const [reached, setReached] = useState(0);
  const [dir, setDir] = useState<1 | -1>(1);
  const sentinel = useRef<HTMLDivElement>(null);
  // The sentinel only exists once the main JSX renders (after the early returns below), so the observer waits for `ready`.
  const ready = !!session && !!data && !loadError && !prefilling;

  useEffect(() => {
    const el = sentinel.current;
    if (!el) return;
    const io = new IntersectionObserver(([e]) => setStuck(!e.isIntersecting), { rootMargin: "-62px 0px 0px 0px" });
    io.observe(el);
    return () => io.disconnect();
  }, [ready]);

  // ?from=<publicId>: start from the configuration of a past game. Runs once per game, so later edits are kept.
  useEffect(() => {
    if (!from || !loggedIn) return;
    let active = true;
    const id = encodeURIComponent(from);
    Promise.all([
      api.get<S["GameStatusResponse"]>(`/game/status/${id}`),
      api.get<S["GamePlayerResponse"][]>(`/game/players/${id}`),
      api.get<S["ConfigurationResponse"]>(`/game/configuration/${id}`),
    ])
      .then(([status, seats, configuration]) => {
        if (!active) return;
        const p = prefillFrom(status, seats, configuration);
        setPlayers(p.players);
        setCounts(p.counts);
        setSettings(p.settings);
        setTimerOn(p.timerMinutes !== null);
        setMinutes(p.timerMinutes ?? DEFAULT_MINUTES);
        setPrefill({ id: from, failed: false });
      })
      .catch(() => active && setPrefill({ id: from, failed: true }));
    return () => {
      active = false;
    };
  }, [from, loggedIn]);

  if (session === null) return <Navigate to="/login" replace />;
  if (session === undefined) return <Skeleton className="h-64 w-full" />;
  if (loadError) {
    return (
      <Alert variant="destructive">
        <AlertDescription>{loadError}</AlertDescription>
      </Alert>
    );
  }
  if (!data || prefilling) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-24 w-full" />
        <Skeleton className="h-24 w-full" />
      </div>
    );
  }

  const step = parseStep(params.get("step"));
  const stepIndex = STEPS.findIndex((s) => s.key === step);
  const furthest = Math.max(reached, stepIndex);
  const timer = { on: timerOn, minutes };
  const me = session.user.username;
  // LARGER_ROLE_NUMBER is forced on when the deck is bigger than the table, MASTER_FREE when the creator is seated: the create body uses the forced list.
  const allSettings = withForced(settings, counts, players, me);
  const locked: Partial<Record<SettingName, string>> = {};
  if (allSettings.includes("LARGER_ROLE_NUMBER") && !settings.includes("LARGER_ROLE_NUMBER")) {
    locked.LARGER_ROLE_NUMBER = t("newGame.options.forcedLarger", { cards: totalOf(counts), players: players.length });
  }
  if (allSettings.includes("MASTER_FREE") && !settings.includes("MASTER_FREE")) {
    locked.MASTER_FREE = t("newGame.options.forcedMasterFree");
  }
  const problemOf = (k: StepKey) => stepProblem(k, { players, me, counts, settings: allSettings });
  const block = problemOf(step);
  const blockText = block ? t(block.key as MessageKey, { ...block.params, setting: settingLabel.MASTER_FREE }) : null;
  // The stepper can't jump past the first step that is blocked (the current one may already be past it).
  const firstBlocked = STEPS.findIndex((s) => s.key !== "summary" && problemOf(s.key));
  const reachedCap = firstBlocked === -1 ? furthest : Math.max(stepIndex, Math.min(furthest, firstBlocked));

  const goTo = (index: number) => {
    setReached(Math.max(furthest, index));
    setDir(index >= stepIndex ? 1 : -1);
    // keeps ?from= in the URL: Back must not restore it and refetch over the edits
    setParams((p) => {
      p.set("step", STEPS[index].key);
      return p;
    });
    window.scrollTo({ top: 0 });
  };

  const create = async () => {
    setSubmitting(true);
    setProblem(null);
    try {
      const res = await api.post<S["CreateGameResponse"]>("/game/create", buildCreateBody(players, counts, allSettings, timer));
      await refresh(); // never rejects; the village exists, so navigate regardless
      navigate(`/village/${res.publicId}`);
    } catch (e) {
      setProblem(toProblem(e, t));
      setSubmitting(false);
    }
  };

  return (
    <div className="mx-auto flex w-full max-w-[760px] flex-col gap-6 pb-40">
      <PageTitle>{t("newGame.title")}</PageTitle>
      {from && prefill?.failed && (
        <Alert variant="destructive">
          <AlertDescription>{t("newGame.prefill.failed")}</AlertDescription>
        </Alert>
      )}
      <div ref={sentinel} aria-hidden="true" className="-mb-6 h-0" />
      <div
        className={cn(
          "sticky top-[62px] z-30 -mx-4 border-b-2 px-4 pt-3 pb-2 transition-[background-color,box-shadow,border-color]",
          stuck ? "lf-nav border-lf-nav-brass shadow-[0_4px_12px_rgba(60,40,20,.18)]" : "border-transparent",
        )}
      >
        <Stepper current={stepIndex} reached={reachedCap} onSelect={goTo} />
      </div>

      <Panel className="flex flex-col gap-4 overflow-hidden">
        <div
          key={step}
          className={cn(
            "flex flex-col gap-4 animate-in fade-in duration-300 ease-out motion-reduce:animate-none",
            dir === 1 ? "slide-in-from-right-8" : "slide-in-from-left-8",
          )}
        >
          <div>
            <h2 className="font-lf-title text-lg text-lf-rubric">{t(STEPS[stepIndex].title)}</h2>
            <p className="text-[15px] text-lf-ink2">{t(STEPS[stepIndex].hint)}</p>
          </div>

          {step === "players" && (
            <PlayersStep players={players} setPlayers={setPlayers} friends={data.friends} me={session.user.username} />
          )}
          {step === "roles" && (
            <RolesStep
              roles={data.roles}
              decks={data.decks}
              counts={counts}
              setCounts={setCounts}
              players={players.length}
              onSaveDeck={(name, comp) => saveDeck(name, comp, players.length)}
            />
          )}
          {step === "options" && (
            <OptionsStep
              settings={data.settings}
              enabled={settings}
              setEnabled={setSettings}
              timerOn={timerOn}
              setTimerOn={setTimerOn}
              minutes={minutes}
              setMinutes={setMinutes}
              locked={locked}
            />
          )}
          {step === "summary" && (
            <SummaryStep
              players={players}
              roles={data.roles}
              counts={counts}
              settings={data.settings}
              enabled={allSettings}
              timer={timer}
              problem={problem}
            />
          )}
        </div>
      </Panel>

      <BottomBar
        stepIndex={stepIndex}
        lastIndex={STEPS.length - 1}
        players={players.length}
        roles={data.roles}
        counts={counts}
        submitting={submitting}
        block={blockText}
        onBack={() => goTo(stepIndex - 1)}
        onNext={() => goTo(stepIndex + 1)}
        onCreate={create}
      />
    </div>
  );
}
