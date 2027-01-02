import { useEffect, useMemo, useRef, useState } from "react";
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
  hasSendableEntry,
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
  targetsOf,
  voteArrows,
  voteBody,
  voteCounts,
  votesReady,
} from "./playState";
import {
  type PackAttack,
  type PackDraft,
  chooseAttack as chooseAttackDraft,
  draftFromPending,
  isConfirmed,
  attacksOf,
  isPackAttack,
  mergePack,
  optionFor,
  packArrows,
  packRequest,
  packView,
  parseDraft,
  rageTargets,
  tapPack,
  waitingFor,
  wolvesOf,
} from "./packState";

/** Where my pack draft is kept: a reload or a remount of the page keeps my wolf and victims until I confirm. */
const packKey = (publicId: string, round: number, me: string) => `lupus.pack.${publicId}.${round}.${me}`;
function storedDraft(key: string): PackDraft | null {
  try {
    return parseDraft(sessionStorage.getItem(key));
  } catch {
    return null; // storage can be off (private mode): the draft then starts empty
  }
}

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
  /** You, to read your confirmed rows and to tell the pack your draft. */
  me?: string;
  /** Card face down: no taps, no submit. */
  hidden: boolean;
  /** The pack mates' live drafts of this night (WebSocket). */
  mateDrafts?: Record<string, PackDraft>;
  /** Master's live draft of the votes (sent on the WebSocket by the parent). */
  onDraftVotes?: (votes: Votes) => void;
  onPlayed: (result: Play) => void;
};

function voteHint(t: TranslateFn, voter: string | null): string {
  return voter ? t("game.hint.voteVoter", { voter }) : t("game.hint.voteStart");
}

function entryHint(t: TranslateFn, options: Options, picks: Picks, active: number | null): string {
  if (!options.actions.some((o) => isActionEntry(o, options.subphase))) return "";
  if (active === null) return t("game.hint.allChosen");
  const o = options.actions[active];
  const label = t(`action.${o.type}`);
  if (o.targets.length === 0) return t("game.hint.nothingToPick", { label });
  if (pickAt(options, picks, active).actor === null) return t("game.hint.pickActor", { label });
  return t("game.hint.pickTarget", { label });
}

/**
 * State of the play form: picks (night/extra), votes (vote subphases), or in MASTER_FREE with a pack that can attack, the pack's
 * draft (attack, designated wolf, targets) agreed with the mates. The pack's entries are not in `formOptions`: the picks cover the others.
 */
export function usePlay({ publicId, options, masterFree, me, hidden, mateDrafts = {}, onDraftVotes, onPlayed }: UsePlayParams) {
  const { t } = useI18n();
  const isVote = isVoteSubphase(options.subphase);
  const packOn = masterFree && !isVote && options.pack.length > 0;
  // with a master: the attack of the chosen wolf
  const [packAttack, setPackAttack] = useState<PackAttack>("MAUL");
  const formOptions: Options = packOn
    ? { ...options, actions: options.actions.filter((o) => !isPackAttack(o.type)) }
    : masterFree ? options : mergePack(options, packAttack);
  // with a master the merged pack entry is the only pack entry; in MASTER_FREE the pack is not in formOptions
  const packIndex = masterFree ? -1 : formOptions.actions.findIndex((o) => isPackAttack(o.type));

  const [picks, setPicks] = useState<Picks>(() => initialPicks(formOptions));
  // a death by plague changes the voters and the targets during a vote: the draft keeps only what is still valid
  const [draftedVotes, setVotes] = useState<Votes>({});
  const votes = useMemo(() => initialVotes(options, draftedVotes), [options, draftedVotes]);
  const [active, setActive] = useState<number | null>(() => nextPendingIndex(formOptions, initialPicks(formOptions), 0));
  const [tappedVoter, setVoter] = useState<string | null>(null);
  const voter = soleVoter(options) ?? (tappedVoter !== null && tappedVoter in votes ? tappedVoter : null);
  // my pack draft: my confirmed rows if I have sent any, else the one kept in the session
  const draftKey = packKey(publicId, options.round, me ?? "");
  const [mine, setMine] = useState<PackDraft>(() => {
    const sent = draftFromPending(options, me ?? "");
    if (sent.attack !== null || sent.actor !== null) return sent;
    return storedDraft(draftKey) ?? sent;
  });
  useEffect(() => {
    try {
      sessionStorage.setItem(draftKey, JSON.stringify(mine));
    } catch {
      // storage can be off: the draft then lasts until the page is left
    }
  }, [draftKey, mine]);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // the latest callback, so the effect below can depend on `votes` only (an inline callback would loop)
  const onDraftVotesRef = useRef(onDraftVotes);
  useEffect(() => {
    onDraftVotesRef.current = onDraftVotes;
  });
  // only in a vote: at night `options` is a new object at each render (inCallOrder), so `votes` changes each time and this would loop
  useEffect(() => {
    if (isVote) onDraftVotesRef.current?.(votes);
  }, [isVote, votes]);

  const voteEntry = options.actions.find((o) => o.type === "VOTE");
  const activeOption = active === null ? undefined : formOptions.actions[active];
  const owner = isVote ? voteEntry : activeOption;
  const canContinue = !masterFree && options.actions.length === 0;

  // MASTER_FREE pack: where the pack is, and whether my confirmed rows are my draft
  const view = packOn ? packView(options, me, mine, mateDrafts) : null;
  const packConfirmed = packOn && isConfirmed(options, me, mine);
  const attackOption = optionFor(options, view?.attack ?? null, view?.actor ?? null);
  // once the lead confirmed, the wolf is locked, and a mate (who only suggests) has nothing to tap
  const mateLocked = view !== null && view.leadConfirmed && !view.isLead;
  const wolves = view?.attackerNeeded && !view.leadConfirmed ? wolvesOf(options) : [];
  const victims = !mateLocked && (view?.step === "target" || view?.step === "agreed") ? (attackOption?.targets ?? []) : [];

  const formReady = isReady(formOptions, picks, masterFree);
  // MASTER_FREE: with no entry at all (the dead at night, most of EXTRA) there is nothing to send, so Confirm stays off
  const sendable = !masterFree || hasSendableEntry(formOptions);
  // in the pack only the lead reaches "agreed" (mates only suggest), and in the collective case everybody does
  const ready = !hidden && (canContinue || (isVote ? votesReady(votes) : packOn ? view?.step === "agreed" && !packConfirmed && formReady : sendable && formReady));

  const activePick: Pick | null = active === null ? null : pickAt(formOptions, picks, active);
  const selected = isVote
    ? { actor: voter, target: voter === null ? null : (votes[voter] ?? null) }
    : packOn
      ? { actor: view?.attackerNeeded ? view.actor : null, target: null }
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
      setVoter(next.voter);
      return;
    }
    // in the pack's night every tap is the pack's: a pack member has no other night entry (a dorky either points, outside the pack, or attacks with it), so nothing falls through
    if (packOn) {
      const next = tapPack(options, me, mine, mateDrafts, username);
      if (next !== mine) setMine(next);
      return;
    }
    if (active === null) return;
    // with a master the pack entry is the wolves': a wolf is chosen first (a second tap clears him), then the victims
    if (active === packIndex && !activeOption?.collective) {
      const wolf = pickAt(formOptions, picks, active).actor;
      if (activeOption && activeOption.actors.length > 1 && activeOption.actors.includes(username)) {
        chooseActor(active, wolf === username ? null : username);
        return;
      }
      if (wolf === null) return;
    }
    const next = tapForEntry(formOptions, picks, active, username);
    if (next === picks) return;
    setPicks(next);
    setActive(nextPendingIndex(formOptions, next, active) ?? active);
  }

  /** With a master: the pack entry's index and attack, and the attacks of its wolf (none when the entry is collective or no wolf is chosen). */
  function masterPackOf() {
    if (packIndex === -1) return null;
    const wolf = pickAt(formOptions, picks, packIndex).actor;
    const attacks = formOptions.actions[packIndex].collective || wolf === null ? [] : attacksOf(options, wolf);
    return { index: packIndex, attack: packAttack, attacks };
  }

  function selectEntry(i: number) {
    setActive(i);
  }

  function chooseActor(i: number, actor: string | null) {
    // a new wolf starts from the normal attack with no victims
    if (i === packIndex) {
      setPackAttack("MAUL");
      setActive(i);
      setPicks((prev) => ({ ...prev, [i]: { actor, target: null, target2: null, skip: false } }));
      return;
    }
    setPicks((prev) => ({ ...prev, [i]: { ...pickAt(formOptions, prev, i), actor, skip: false } }));
  }

  /** With a master: the attack of the chosen wolf; a change keeps the first victim only. */
  function chooseMasterAttack(attack: PackAttack) {
    setActive(packIndex);
    if (attack === packAttack) return;
    setPackAttack(attack);
    setPicks((prev) => ({ ...prev, [packIndex]: { ...pickAt(formOptions, prev, packIndex), target2: null } }));
  }

  function skip(i: number) {
    const o = formOptions.actions[i];
    if (!o || !isActionEntry(o, formOptions.subphase) || o.required) return;
    const cur = pickAt(formOptions, picks, i);
    const next = { ...picks, [i]: { ...cur, skip: !cur.skip, target: null, target2: null } };
    setPicks(next);
    if (!cur.skip) setActive(nextPendingIndex(formOptions, next, i) ?? i);
  }

  async function submit() {
    if (!ready || sending) return;
    if (canContinue) await send({ actions: [] });
    else if (isVote) await send(voteBody(votes));
    else if (packOn) await send({ actions: [...(playBody(formOptions, picks, true).actions ?? []), ...packRequest(options, me, mine)] });
    else await send(playBody(formOptions, picks, masterFree));
  }

  // the index comes from plagueTargets, which reads options.actions (the pack's entries are not in formOptions)
  async function sendPlague(entryIndex: number, actor: string, target: string) {
    const entry = options.actions[entryIndex];
    if (entry) await send(plagueBody(entry, actor, target));
  }

  // what the instruction line needs: the entry to choose now (or the plague report), and whether there is anything to choose
  const activeType = activeOption?.type ?? null;
  const hasActions = formOptions.actions.some((o) => isActionEntry(o, options.subphase) && o.type !== "SLEEP");
  // by day the plague is reported by its spreader's block below the table (its own POST)
  const plagueReport = options.subphase !== "NIGHT" && options.actions.some((o) => o.type === "PLAGUE" && o.targets.length > 0);

  // while the wolf is being chosen the whole pack glows; once agreed, only he does. Only the possible wolves and the targets can be tapped
  const packTable = packOn && view
    ? {
        actors: view.attackerNeeded && view.lead !== null ? [view.lead] : [...new Set([...wolves, ...options.pack])],
        targets: victims,
        tappable: [...wolves, ...victims],
      }
    : null;

  const arrows: Arrow[] = isVote
    ? voteArrows(votes)
    : packOn
      ? [...packArrows(options, me, mine, mateDrafts), ...pickArrows(formOptions, picks)]
      : pickArrows(formOptions, picks);
  // the berserk attack numbers its victims on the table, and so do the other entries with two or more targets
  const numbered = packOn
    ? rageTargets(options, me, mine, mateDrafts)
    : formOptions.actions.flatMap((o, i) => {
        const p = pickAt(formOptions, picks, i);
        return o.count > 1 && !p.skip ? targetsOf(p) : [];
      });
  // MASTER_FREE: staying home is a VISIT skipped. Shown while the VISIT is the active entry, or the only one (then it stays after a choice)
  const actionIndexes = formOptions.actions.flatMap((o, i) => (isActionEntry(o, formOptions.subphase) ? [i] : []));
  const visitIndex = formOptions.actions.findIndex((o) => o.type === "VISIT");
  const stayHomeOn = masterFree && visitIndex !== -1 && (active === visitIndex || (actionIndexes.length === 1 && actionIndexes[0] === visitIndex));
  const stayHome = stayHomeOn ? { chosen: pickAt(formOptions, picks, visitIndex).skip, toggle: () => skip(visitIndex) } : null;

  return {
    formOptions,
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
    actors: packTable?.actors ?? owner?.actors ?? [],
    targets: packTable?.targets ?? (active === packIndex && pickAt(formOptions, picks, active).actor === null ? [] : owner?.targets ?? []),
    /** Seats that take a tap (the pack only); undefined = the table decides. */
    tappable: packTable?.tappable,
    selected,
    arrows,
    numbered,
    /** The rows a POST would send now: with a master they are shared live, and the server shows each player only what he may read. */
    draftActions: playBody(formOptions, picks, masterFree).actions ?? [],
    counts: voteCounts(votes),
    hint: isVote ? voteHint(t, voter) : entryHint(t, formOptions, picks, active),
    /** Targets of the active entry (1 unless RAGE, SWAP or CHARM), for the instruction line. */
    activeCount: activeOption?.count ?? 1,
    /** MASTER_FREE: the harlot's "stay home" choice, null when no VISIT is to choose now. */
    stayHome,
    tap,
    selectEntry,
    chooseActor,
    chooseMasterAttack,
    /** With a master: the merged pack entry (its index, attack and the wolf's attacks), null in MASTER_FREE. */
    masterPack: masterPackOf(),
    skip,
    submit,
    sendPlague,
    /** MASTER_FREE pack: the pack's state and draft (null when the pack does not attack tonight). */
    packOn,
    pack: view,
    packConfirmed,
    packWaiting: packOn && packConfirmed ? waitingFor(options, me, mine) : [],
    myDraft: mine,
    /** The attacks of my wolf, when there is a choice to show (not in the wolf step), and who chose each one. */
    attacks: packOn && view && view.step !== "attacker" && view.attacks.length > 1 ? view.attacks : [],
    attackBy: view?.attackBy ?? {},
    /** A mate's attack toggles are disabled once the lead confirmed (the lead alone decides). */
    attackLocked: mateLocked,
    chooseAttack: (attack: PackAttack) => {
      if (!mateLocked) setMine((cur) => chooseAttackDraft(cur, attack));
    },
    /** The agreed wolf can still be changed (several possible wolves, the lead has not confirmed): takes back my choice, like a second tap on him. */
    changeWolf: view?.attackerNeeded && view.lead !== null && !view.leadConfirmed ? () => tap(view.lead!) : undefined,
    hasActions,
    activeType,
    plagueReport,
    canVote: Object.keys(votes).length > 0,
  };
}

export type PlayApi = ReturnType<typeof usePlay>;
