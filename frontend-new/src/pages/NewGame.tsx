import { useState } from "react";
import { Navigate, useNavigate, useSearchParams } from "react-router";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Skeleton } from "@/components/ui/skeleton";
import { PageTitle, Panel } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useSession } from "@/session";
import { BottomBar } from "./newGame/BottomBar";
import { OptionsStep } from "./newGame/OptionsStep";
import { PlayersStep } from "./newGame/PlayersStep";
import { RolesStep } from "./newGame/RolesStep";
import { Stepper } from "./newGame/Stepper";
import { SummaryStep } from "./newGame/SummaryStep";
import { STEPS, buildCreateBody, parseStep, toProblem, type Counts, type Problem, type SettingName } from "./newGame/helpers";
import { useDeckActions } from "./newGame/useDeckActions";
import { useNewGameData } from "./newGame/useNewGameData";

const DEFAULT_MINUTES = 3;

/** Wizard to create a village: players, roles, options, summary. The step lives in ?step=. */
export function NewGame() {
  const { session, refresh } = useSession();
  const { t } = useI18n();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const { data, error: loadError, reloadDecks } = useNewGameData(!!session);
  const { saveDeck, deleteDeck } = useDeckActions(reloadDecks);

  const [players, setPlayers] = useState<string[]>([]);
  const [counts, setCounts] = useState<Counts>({});
  const [settings, setSettings] = useState<SettingName[]>([]);
  const [timerOn, setTimerOn] = useState(false);
  const [minutes, setMinutes] = useState(DEFAULT_MINUTES);
  const [submitting, setSubmitting] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);

  if (session === null) return <Navigate to="/login" replace />;
  if (session === undefined) return <Skeleton className="h-64 w-full" />;
  if (loadError) {
    return (
      <Alert variant="destructive">
        <AlertDescription>{loadError}</AlertDescription>
      </Alert>
    );
  }
  if (!data) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-24 w-full" />
        <Skeleton className="h-24 w-full" />
      </div>
    );
  }

  const step = parseStep(params.get("step"));
  const stepIndex = STEPS.findIndex((s) => s.key === step);
  const timer = { on: timerOn, minutes };

  const goTo = (index: number) => {
    setParams({ step: STEPS[index].key });
    window.scrollTo({ top: 0 });
  };

  const create = async () => {
    setSubmitting(true);
    setProblem(null);
    try {
      const res = await api.post<S["CreateGameResponse"]>("/game/create", buildCreateBody(players, counts, settings, timer));
      await refresh(); // never rejects; the village exists, so navigate regardless
      navigate(`/village/${res.publicId}`);
    } catch (e) {
      setProblem(toProblem(e, t));
      setSubmitting(false);
    }
  };

  return (
    <div className="mx-auto flex w-full max-w-[760px] flex-col gap-6">
      <PageTitle>{t("newGame.title")}</PageTitle>
      <Stepper current={stepIndex} />

      <Panel className="flex flex-col gap-4">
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
            onDeleteDeck={deleteDeck}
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
          />
        )}
        {step === "summary" && (
          <SummaryStep
            players={players}
            roles={data.roles}
            counts={counts}
            settings={data.settings}
            enabled={settings}
            timer={timer}
            problem={problem}
          />
        )}
      </Panel>

      <BottomBar
        stepIndex={stepIndex}
        lastIndex={STEPS.length - 1}
        players={players.length}
        roles={data.roles}
        counts={counts}
        submitting={submitting}
        onBack={() => goTo(stepIndex - 1)}
        onNext={() => goTo(stepIndex + 1)}
        onCreate={create}
      />
    </div>
  );
}
