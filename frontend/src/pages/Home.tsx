import { useState, type ReactNode, type UIEvent } from "react";
import { Link } from "react-router";
import { CalendarDays, ChevronDown, Moon, Sun, Users } from "lucide-react";
import type { S } from "@/api/types";
import { useSession } from "@/session";
import { useGet } from "@/lib/useGet";
import { useLabels } from "@/lib/labels";
import { cn } from "@/lib/utils";
import { plural, useI18n } from "@/i18n";
import { Ornament, Panel, UserToken } from "@/components/lupus";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";

type Game = S["GameSummaryResponse"];
type Live = S["LiveGameResponse"];
type Round = Pick<Game, "phase" | "round" | "subphase">;
type Get<T> = ReturnType<typeof useGet<T>>;

const H1 = "font-lf-title text-3xl font-bold sm:text-4xl";
const ROW_TITLE = "font-lf-heading font-bold text-lf-ink";
const META = "flex items-center gap-1.5 text-sm font-semibold text-lf-ink";
// 3 rows (min-h-28 on mobile, h-20 from 480px, where text and chips fit side by side) + 2 gaps (gap-2) + 0.5rem, so the fourth row peeks in.
const BOARD_LIST = "flex max-h-[22.5rem] min-[480px]:max-h-[16.5rem] snap-y snap-mandatory flex-col gap-2 overflow-y-auto pr-1 lf-scroll";
// Rows the board shows without scrolling; fewer live villages leave room for the user's finished ones.
const BOARD_ROWS = 3; // rows that fit in BOARD_LIST's max-h
const FADE = "mask-b-from-80%"; // fades the last visible row: hints that the list scrolls

// Winner → faction look (colour token + Font Awesome icon); presentation only.
const WINNER_LOOK: Record<NonNullable<Game["winner"]>, { color: string; ink: string; icon: string }> = {
  FARMERS: { color: "var(--lf-faction-good)", ink: "var(--lf-faction-good-ink)", icon: "fa-fire-alt" },
  WOLVES: { color: "var(--lf-faction-evil)", ink: "var(--lf-faction-evil-ink)", icon: "fa-moon" },
  HAMSTER: { color: "var(--lf-faction-stealer)", ink: "var(--lf-faction-stealer-ink)", icon: "fa-user-secret" },
  JESTER: { color: "var(--lf-faction-stealer)", ink: "var(--lf-faction-stealer-ink)", icon: "fa-theater-masks" },
  DRAW: { color: "var(--lf-faction-neutral)", ink: "var(--lf-faction-neutral-ink)", icon: "fa-balance-scale" },
};

function ErrorBox({ message }: { message: string }) {
  return (
    <Alert variant="destructive">
      <AlertDescription>{message}</AlertDescription>
    </Alert>
  );
}

// Logged in: create a village. Logged out: go to the login form.
function StartButton() {
  const { session } = useSession();
  const { t } = useI18n();
  if (session === undefined) return null; // session still loading
  if (!session) {
    return (
      <Button asChild size="lg">
        <Link to="/login">{t("home.start.login")}</Link>
      </Button>
    );
  }
  return (
    <Button asChild size="lg">
      <Link to="/village/new">{t("home.start.create")}</Link>
    </Button>
  );
}

// Centered block under the welcome title: ornament, content, action below.
function CurrentPanel({ action, children }: { action: ReactNode; children: ReactNode }) {
  return (
    <div className="flex w-full flex-col items-center gap-3">
      <Ornament className="w-full" />
      {children}
      <div className="pt-1">{action}</div>
    </div>
  );
}

// "Round 3 · Day · Vote" (the subphase is left out at night: it has no meaningful value there).
function useRoundText() {
  const { t } = useI18n();
  const { phaseLabel, subphaseLabel } = useLabels();
  return ({ phase, round, subphase }: Round) => {
    const text = t("home.live.round", { round, phase: phaseLabel[phase] });
    return subphase === "NIGHT" ? text : `${text} · ${subphaseLabel[subphase]}`;
  };
}

const META_CHIP =
  "inline-flex items-center gap-1.5 rounded-full border border-lf-brass px-3 py-1 text-sm font-bold font-lf-heading text-lf-ink";

// Winner and round chips of a board row: one fixed width, same text as META. They shrink together on very narrow screens.
const ROW_CHIP = "inline-flex w-[7.25rem] min-w-0 items-center justify-center gap-1 rounded-full px-2 py-0.5 text-sm font-semibold whitespace-nowrap";

// Round, phase and subphase in a felt pill; `short` ("R5 · Night", the icon tells day from night) for the board rows.
function PhaseChip({ phase, round, subphase, short }: Round & { short?: boolean }) {
  const { t } = useI18n();
  const { subphaseLabel } = useLabels();
  const full = useRoundText()({ phase, round, subphase });
  const PhaseIcon = phase === "NIGHT" ? Moon : Sun;
  if (short) {
    const step = subphase === "BALLOT_1" || subphase === "BALLOT_2" ? t(`home.live.short.${subphase}`) : subphaseLabel[subphase];
    return (
      <span title={full} className={cn(ROW_CHIP, "bg-lf-felt text-lf-on-felt")}>
        <PhaseIcon className="size-3.5 shrink-0" aria-hidden />
        <span className="truncate" aria-hidden="true">{t("home.live.roundShort", { round, step })}</span>
        <span className="sr-only">{full}</span>
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full bg-lf-felt px-3 py-1 text-sm font-bold font-lf-heading text-lf-on-felt">
      <PhaseIcon className="size-3.5" aria-hidden />
      {full}
    </span>
  );
}

function CurrentCard({ game }: { game: Game }) {
  const { t } = useI18n();
  return (
    <div className="flex w-full flex-col items-center gap-3">
      <Ornament className="w-full" />
      <Link
        to={`/village/${game.publicId}`}
        className="group w-full flex flex-col items-center gap-3 rounded-lg border border-transparent px-6 py-3 transition-colors hover:border-lf-brass hover:bg-lf-hl focus-visible:border-lf-brass focus-visible:bg-lf-hl focus-visible:outline-none"
      >
        <span className="text-xs font-bold uppercase tracking-widest text-lf-ink2">{t("home.current.title")}</span>
        <span className="font-lf-heading text-2xl font-bold text-lf-ink underline-offset-4 group-hover:underline">
          {game.publicId}
        </span>
        <span className="flex flex-wrap justify-center gap-2">
          <span className={META_CHIP}>{game.master ? t("home.mine.master") : t("home.mine.player")}</span>
          <span className={META_CHIP}>
            <Users className="size-3.5" aria-hidden />
            {plural(t, "home.live.players", game.players)}
          </span>
          <PhaseChip phase={game.phase} round={game.round} subphase={game.subphase} />
        </span>
      </Link>
    </div>
  );
}

function MyVillage({ games }: { games: Get<Game[]> }) {
  const { t } = useI18n();
  if (games.error) return <ErrorBox message={games.error} />;
  if (!games.data) return <Skeleton className="h-20 w-full" />;
  const current = games.data.find((g) => g.endedAt === null);
  if (current) return <CurrentCard game={current} />;
  return (
    <CurrentPanel action={<StartButton />}>
      <p className="max-w-md font-lf-heading text-lf-ink2">{t("home.current.none")}</p>
    </CurrentPanel>
  );
}

function LoggedInWelcome({ username, games }: { username: string; games: Get<Game[]> }) {
  const { t } = useI18n();
  return (
    <>
      <h1 className={H1}>
        {t("home.welcome")} <span className="text-lf-rubric">{username}</span>
      </h1>
      <MyVillage games={games} />
    </>
  );
}

function GuestWelcome() {
  const { t } = useI18n();
  return (
    <>
      <h1 className={H1}>Lupus in Fabula</h1>
      <p className="max-w-md text-lf-ink2">{t("home.hero.intro")}</p>
      <StartButton />
    </>
  );
}

// Block 1. While the session loads, only the title is shown.
function WelcomePanel({ games }: { games: Get<Game[]> }) {
  const { session } = useSession();
  return (
    <Panel className="flex flex-col items-center gap-5 p-6 text-center">
      {session === undefined && <h1 className={H1}>Lupus in Fabula</h1>}
      {session && <LoggedInWelcome username={session.user.username} games={games} />}
      {session === null && <GuestWelcome />}
    </Panel>
  );
}

function BoardPanel({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Panel className="flex flex-col gap-3 p-5">
      <h2 className="font-lf-heading text-xl font-bold text-lf-rubric">{title}</h2>
      <Ornament />
      {children}
    </Panel>
  );
}

/** A BOARD_LIST that fades its bottom and counts the rows still below while there are any. */
function ScrollList({ children }: { children: ReactNode[] }) {
  const { t } = useI18n();
  const total = children.length;
  const [below, setBelow] = useState(Math.max(0, total - BOARD_ROWS));
  function onScroll(e: UIEvent<HTMLUListElement>) {
    const el = e.currentTarget;
    const row = el.scrollHeight / total; // rows have about the same height
    setBelow(Math.max(0, Math.round((el.scrollHeight - el.scrollTop - el.clientHeight) / row)));
  }
  return (
    <>
      <ul className={cn(BOARD_LIST, below > 0 && FADE)} onScroll={onScroll}>
        {children}
      </ul>
      {total > BOARD_ROWS && (
        <p
          aria-hidden={below === 0}
          className={cn(
            "mt-2 flex h-5 items-center justify-center gap-1.5 text-sm text-lf-ink2 transition-opacity",
            below === 0 && "opacity-0",
          )}
        >
          <ChevronDown aria-hidden="true" className="size-4 motion-safe:animate-[lf-nudge_1.6s_ease-in-out_infinite]" />
          {t("home.board.more", { count: below })}
        </p>
      )}
    </>
  );
}

// Winner chip: faction colour, icon and the winner's label.
function WinnerChip({ winner }: { winner: NonNullable<Game["winner"]> }) {
  const { winnerLabel } = useLabels();
  const look = WINNER_LOOK[winner];
  return (
    <span
      className={ROW_CHIP}
      style={{ backgroundColor: look.color, color: look.ink }}
    >
      <i className={cn("fas shrink-0 text-xs", look.icon)} aria-hidden="true" />
      <span className="truncate">{winnerLabel[winner]}</span>
    </span>
  );
}

// One tile per row: the whole tile is the link to the village; `accent` colours its left edge.
function BoardRow({ publicId, accent, aside, children }: { publicId: string; accent: string; aside?: ReactNode; children: ReactNode }) {
  return (
    <li className="shrink-0 snap-start min-[480px]:h-20">
      <Link
        to={`/village/${publicId}`}
        className="flex min-h-28 flex-col justify-center gap-1.5 rounded-sm border border-lf-brass/40 border-l-4 bg-lf-page-stripe/70 px-3 py-2 transition-colors min-[480px]:h-full min-[480px]:min-h-0 min-[480px]:flex-row min-[480px]:items-center min-[480px]:justify-start min-[480px]:gap-3 min-[480px]:py-0 hover:bg-lf-hl focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none"
        style={{ borderLeftColor: accent }}
      >
        <div className="flex min-w-0 flex-col gap-1 min-[480px]:flex-1">{children}</div>
        {aside && <div className="flex min-w-0 items-center gap-1.5 min-[480px]:shrink-0 min-[480px]:flex-col min-[480px]:items-end min-[480px]:gap-1">{aside}</div>}
      </Link>
    </li>
  );
}

function LiveRow({ game }: { game: Live }) {
  const { t } = useI18n();
  const chip = <PhaseChip short phase={game.phase} round={game.round} subphase={game.subphase} />;
  return (
    <BoardRow publicId={game.publicId} accent="var(--lf-felt)" aside={chip}>
      <div className="flex min-w-0 items-center gap-2">
        <span className={cn(ROW_TITLE, "truncate")}>{game.publicId}</span>
        {game.settings.includes("MASTER_FREE") && (
          <Badge variant="outline" className="shrink-0">
            {t("home.live.noMaster")}
          </Badge>
        )}
      </div>
      <div className="flex items-center gap-3 text-sm text-lf-ink2">
        {game.master && (
          <span className="flex min-w-0 items-center gap-2">
            <UserToken username={game.master} color={game.masterColor} size="sm" />
            <span className="truncate">{game.master}</span>
          </span>
        )}
        <span className="flex shrink-0 items-center gap-1.5">
          <Users className="size-3.5" aria-hidden />
          {plural(t, "home.live.players", game.players)}
        </span>
      </div>
    </BoardRow>
  );
}

function RecentRow({ game }: { game: Game }) {
  const { t } = useI18n();
  const { formatDate } = useLabels();
  const accent = game.winner ? WINNER_LOOK[game.winner].color : "var(--lf-brass)";
  const aside = (
    <>
      {game.winner && <WinnerChip winner={game.winner} />}
      <PhaseChip short phase={game.phase} round={game.round} subphase={game.subphase} />
    </>
  );
  return (
    <BoardRow publicId={game.publicId} accent={accent} aside={aside}>
      <span className={cn(ROW_TITLE, "truncate")}>{game.publicId}</span>
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        {game.endedAt && (
          <time dateTime={game.endedAt} className={META}>
            <CalendarDays className="size-3.5" aria-hidden />
            {formatDate(game.endedAt)}
          </time>
        )}
        <span className={META}>
          <Users className="size-3.5" aria-hidden />
          {plural(t, "home.live.players", game.players)}
        </span>
      </div>
    </BoardRow>
  );
}

// No button here: the welcome panel above already has it.
function NoGamesBoard() {
  const { t } = useI18n();
  return (
    <BoardPanel title={t("home.section.live")}>
      <p className="py-4 text-center text-lf-ink2">{t("home.live.empty")}</p>
    </BoardPanel>
  );
}

// Logged in, no village in play: the user's finished games, or the empty state.
function RecentBoard({ games }: { games: Get<Game[]> }) {
  const { t } = useI18n();
  if (games.error) return <ErrorBox message={games.error} />;
  if (!games.data) return <Skeleton className="h-60 w-full" />;
  const finished = games.data.filter((g) => g.endedAt !== null);
  if (finished.length === 0) return <NoGamesBoard />;
  return (
    <BoardPanel title={t("home.board.recent")}>
      <ScrollList>
        {finished.map((g) => (
          <RecentRow key={g.publicId} game={g} />
        ))}
      </ScrollList>
    </BoardPanel>
  );
}

// Block 2: villages in play; without them, the user's recent games.
function GamesBoard({ live, games }: { live: Get<Live[]>; games: Get<Game[]> }) {
  const { session } = useSession();
  const { t } = useI18n();
  if (live.error) return <ErrorBox message={live.error} />;
  if (!live.data || session === undefined) return <Skeleton className="h-60 w-full" />;
  if (live.data.length > 0) {
    const room = BOARD_ROWS - live.data.length;
    const finished = room > 0 ? (games.data ?? []).filter((g) => g.endedAt !== null).slice(0, room) : [];
    return (
      <BoardPanel title={t("home.section.live")}>
        <ScrollList>
          {live.data.map((g) => (
            <LiveRow key={g.publicId} game={g} />
          ))}
        </ScrollList>
        {finished.length > 0 && (
          <>
            <h3 className="mt-2 font-lf-heading text-base font-bold text-lf-ink2">{t("home.board.recent")}</h3>
            <ul className={BOARD_LIST}>
              {finished.map((g) => (
                <RecentRow key={g.publicId} game={g} />
              ))}
            </ul>
          </>
        )}
      </BoardPanel>
    );
  }
  return session ? <RecentBoard games={games} /> : <NoGamesBoard />;
}

export function Home() {
  const { session } = useSession();
  // one GET each, shared by the welcome block and the board; the list is only for logged-in users
  const live = useGet<Live[]>("/game/live", true);
  const games = useGet<Game[]>("/game/list", Boolean(session));
  return (
    <div className="mx-auto flex w-full max-w-3xl flex-col gap-6 md:pt-6">
      <WelcomePanel games={games} />
      <GamesBoard live={live} games={games} />
    </div>
  );
}
