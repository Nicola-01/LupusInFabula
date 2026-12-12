import { useEffect, useRef, useState } from "react";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { useI18n, type TranslateFn } from "@/i18n";
import type { Arrow } from "../table/GameTable";
import {
  type Options,
  type PlayRequest,
  type Picks,
  type Pick,
  type Votes,
  initialPicks,
  initialVotes,
  isActionEntry,
  isReady,
  isVoteSubphase,
  nextPendingIndex,
  pickArrows,
  pickAt,
  playBody,
  plagueBody,
  tapForEntry,
  tapForVote,
  voteArrows,
  voteBody,
  voteCounts,
  votesReady,
} from "./playState";

type Play = S["PlayResponse"];

/** The only voter (MASTER_FREE: you), kept selected so one tap votes. */
const soleVoter = (options: Options) => {
  const actors = options.actions.find((o) => o.type === "VOTE")?.actors ?? [];
  return actors.length === 1 ? actors[0] : null;
};

export type UsePlayParams = {
  publicId: string;
  options: Options;
  masterFree: boolean;
  /** Master's live draft of the votes (sent on the WebSocket by the parent). */
  onDraftVotes?: (votes: Votes) => void;
  onPlayed: (result: Play) => void;
};

function voteHint(t: TranslateFn, voter: string | null): string {
  return voter ? t("game.hint.voteVoter", { voter }) : t("game.hint.voteStart");
}

function entryHint(t: TranslateFn, options: Options, picks: Picks, active: number | null): string {
  if (!options.actions.some(isActionEntry)) return "";
  if (active === null) return t("game.hint.allChosen");
  const o = options.actions[active];
  const label = t(`action.${o.type}`);
  if (o.targets.length === 0) return t("game.hint.nothingToPick", { label });
  if (pickAt(options, picks, active).actor === null) return t("game.hint.pickActor", { label });
  return t("game.hint.pickTarget", { label });
}

/** State of the play form: picks (night/extra) or votes (vote subphases), plus the request. */
export function usePlay({ publicId, options, masterFree, onDraftVotes, onPlayed }: UsePlayParams) {
  const { t } = useI18n();
  const [picks, setPicks] = useState<Picks>(() => initialPicks(options));
  const [votes, setVotes] = useState<Votes>(() => initialVotes(options));
  const [active, setActive] = useState<number | null>(() =>
    nextPendingIndex(options, initialPicks(options), 0),
  );
  const [voter, setVoter] = useState<string | null>(() => soleVoter(options));
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // the latest callback, so the effect below can depend on `votes` only (an inline callback would loop)
  const onDraftVotesRef = useRef(onDraftVotes);
  useEffect(() => {
    onDraftVotesRef.current = onDraftVotes;
  });
  useEffect(() => {
    onDraftVotesRef.current?.(votes);
  }, [votes]);

  const isVote = isVoteSubphase(options.subphase);
  const voteEntry = options.actions.find((o) => o.type === "VOTE");
  const activeOption = active === null ? undefined : options.actions[active];
  const owner = isVote ? voteEntry : activeOption;
  const canContinue = !masterFree && options.actions.length === 0;
  const ready = canContinue || (isVote ? votesReady(votes) : isReady(options, picks));

  const activePick: Pick | null = active === null ? null : pickAt(options, picks, active);
  const selected = isVote
    ? { actor: voter, target: voter === null ? null : (votes[voter] ?? null) }
    : { actor: activePick?.actor ?? null, target: activePick?.target ?? null };

  function send(body: PlayRequest) {
    setSending(true);
    setError(null);
    return api
      .post<Play>(`/game/actions/${publicId}`, body)
      .then(onPlayed)
      .catch((e: unknown) => setError(e instanceof Error ? e.message : String(e)))
      .finally(() => setSending(false));
  }

  function tap(username: string) {
    if (isVote) {
      const next = tapForVote(votes, voter, username, voteEntry);
      setVotes(next.votes);
      setVoter(soleVoter(options) ?? next.voter);
      return;
    }
    if (active === null) return;
    const next = tapForEntry(options, picks, active, username);
    if (next === picks) return;
    setPicks(next);
    setActive(nextPendingIndex(options, next, active) ?? active);
  }

  function selectEntry(i: number) {
    setActive(i);
  }

  function chooseActor(i: number, actor: string) {
    setPicks((prev) => ({ ...prev, [i]: { ...pickAt(options, prev, i), actor, skip: false } }));
  }

  function skip(i: number) {
    const o = options.actions[i];
    if (!o || !isActionEntry(o) || o.required) return;
    const cur = pickAt(options, picks, i);
    const next = { ...picks, [i]: { ...cur, skip: !cur.skip, target: null } };
    setPicks(next);
    if (!cur.skip) setActive(nextPendingIndex(options, next, i) ?? i);
  }

  async function submit() {
    if (!ready || sending) return;
    if (canContinue) await send({ actions: [] });
    else if (isVote) await send(voteBody(votes));
    else await send(playBody(options, picks));
  }

  async function sendPlague(entryIndex: number, actor: string, target: string) {
    const entry = options.actions[entryIndex];
    if (entry) await send(plagueBody(entry, actor, target));
  }

  const arrows: Arrow[] = isVote ? voteArrows(votes) : pickArrows(options, picks);

  return {
    picks,
    votes,
    active,
    voter,
    sending,
    error,
    isVote,
    canContinue,
    masterFree,
    ready,
    /** Options of the chosen entry (or of the vote), for the table to highlight. */
    actors: owner?.actors ?? [],
    targets: owner?.targets ?? [],
    selected,
    arrows,
    counts: voteCounts(votes),
    hint: isVote ? voteHint(t, voter) : entryHint(t, options, picks, active),
    tap,
    selectEntry,
    chooseActor,
    skip,
    submit,
    sendPlague,
  };
}

export type PlayApi = ReturnType<typeof usePlay>;
