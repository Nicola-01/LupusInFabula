import { useState, type CSSProperties } from "react";
import type { S } from "@/api/types";
import { cn } from "@/lib/utils";
import { useI18n, type TranslateFn } from "@/i18n";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Panel, UserToken, factionOf } from "@/components/lupus";
import { useLabels } from "@/lib/labels";
import { useRoles } from "@/lib/useRoles";
import { entryDone, isActionEntry, pickAt, playBody, targetsOf, voteBody } from "./playState";
import type { PlayApi } from "./usePlay";

type Options = S["ActionsResponse"];

function ChoiceSelect(props: {
  label: string;
  placeholder: string;
  value: string;
  items: string[];
  onChange: (value: string) => void;
}) {
  return (
    <Select value={props.value} onValueChange={props.onChange}>
      <SelectTrigger size="sm" className="w-40" aria-label={props.label}>
        <SelectValue placeholder={props.placeholder} />
      </SelectTrigger>
      <SelectContent>
        {props.items.map((item) => (
          <SelectItem key={item} value={item}>
            {item}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );
}

/** One action to choose, as a sentence: "Kevin mauls Bubis", with a blank where a name is missing. Highlighted (in the actor's faction colour) = the one the table taps go to; check = chosen. */
function ActionRow({ play, options, index, color }: { play: PlayApi; options: Options; index: number; color: string }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  const o = options.actions[index];
  const p = pickAt(options, play.picks, index);
  const label = t(`action.${o.type}`);
  const active = play.active === index;
  const done = !p.skip && entryDone(o, p);
  const pickActor = o.actors.length > 1 && !o.collective;
  const who = o.collective ? o.actors : p.actor ? [p.actor] : [];
  const targets = targetsOf(p);
  const blank = <span className="border-b border-dashed border-lf-ink2 text-lf-ink2">{t("game.bar.blank")}</span>;
  return (
    <li
      style={{ "--row": color } as CSSProperties}
      className={cn("flex min-h-11 items-center gap-2 rounded-md px-2 py-1", active && "bg-[color-mix(in_srgb,var(--row)_18%,transparent)] ring-1 ring-(--row)")}
    >
      {pickActor && (
        <ChoiceSelect
          label={t("game.bar.who", { label })}
          placeholder={t("game.bar.whoPlaceholder")}
          value={p.actor ?? ""}
          items={o.actors}
          onChange={(actor) => play.chooseActor(index, actor)}
        />
      )}
      <button
        type="button"
        aria-pressed={active}
        onClick={() => play.selectEntry(index)}
        className="flex min-h-9 min-w-0 flex-1 items-center gap-2 text-left focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lf-brass"
      >
        {!pickActor && who[0] && <UserToken username={who[0]} size="sm" />}
        <span className={cn("min-w-0 break-words", p.skip && "text-lf-ink2")}>
          <b className={cn(pickActor && "sr-only")}>{who.join(", ")}</b>{" "}
          {p.skip ? (
            t("game.bar.skipped")
          ) : (
            <>
              <span className="text-(--row)">{o.type === "MAUL" && who.length > 1 ? t("verb.MAUL_MANY") : verbLabel[o.type]}</span>{" "}
              {o.targets.length > 0 && (targets.length > 0 ? <b>{targets.join(", ")}</b> : blank)}
              {o.type === "RAGE" && targets.length === 1 && <>, {blank}</>}
            </>
          )}
        </span>
      </button>
      {!o.required && (
        <Button size="sm" variant="ghost" onClick={() => play.skip(index)}>
          {p.skip ? t("game.bar.undo") : t("game.bar.skip")}
        </Button>
      )}
      <span className="grid w-5 shrink-0 place-items-center">
        {done && (
          <>
            <i className="fas fa-check text-lf-ink" aria-hidden="true" />
            <span className="sr-only">{t("game.bar.chosen")}</span>
          </>
        )}
      </span>
    </li>
  );
}

function NowActing({ play, options, players }: { play: PlayApi; options: Options; players: S["GamePlayerResponse"][] }) {
  const { t } = useI18n();
  const roles = useRoles();
  const indexes = options.actions.flatMap((o, i) => (isActionEntry(o, options.subphase) ? [i] : []));
  if (indexes.length === 0) return null;
  return (
    <Panel className="mx-auto w-full max-w-lg p-2">
      <ul aria-label={t("game.nowActing")} className="flex list-none flex-col gap-0.5 p-0">
        {indexes.map((i) => {
          const o = options.actions[i];
          const p = pickAt(options, play.picks, i);
          // the colour is the acting player's faction; no visible role (or unknown type) = neutral ink
          const actor = o.collective ? o.actors[0] : (p.actor ?? o.actors[0]);
          const role = players.find((pl) => pl.username === actor)?.role;
          const type = role ? roles?.get(role)?.type : undefined;
          const color = type ? factionOf(type).color : "var(--lf-ink2)";
          return <ActionRow key={i} play={play} options={options} index={i} color={color} />;
        })}
      </ul>
    </Panel>
  );
}

function submitLabel(t: TranslateFn, play: PlayApi, subphase: Options["subphase"]): string {
  if (play.masterFree) return t("game.bar.confirm"); // MASTER_FREE: you confirm your own choice, the backend resolves when everyone has
  if (play.isVote) return t("game.bar.sendVotes");
  if (play.canContinue) return t("game.bar.continue");
  return subphase === "NIGHT" ? t("game.bar.resolveNight") : t("game.bar.confirm");
}

function summaryLines(t: TranslateFn, play: PlayApi, options: Options): string[] {
  if (play.canContinue) return [t("game.bar.noActions")];
  if (play.isVote) {
    // one line per target, most voted first: "anna, bob vote carl"
    const byTarget = new Map<string, string[]>();
    for (const v of voteBody(play.votes).votes ?? []) byTarget.set(v.target, [...(byTarget.get(v.target) ?? []), v.voter]);
    return [...byTarget]
      .sort((a, b) => b[1].length - a[1].length)
      .map(([target, voters]) => (voters.length === 1 ? t("game.bar.votes", { voter: voters[0], target }) : t("game.bar.votesMany", { voters: voters.join(", "), target })));
  }
  return (playBody(options, play.picks, play.masterFree).actions ?? []).map((a) =>
    a.target
      ? t("game.bar.summaryTarget", { action: t(`action.${a.type}`), actor: a.actor, target: a.target })
      : t("game.bar.summary", { action: t(`action.${a.type}`), actor: a.actor }),
  );
}

/** The submit button and its confirm dialog. No wrapper: the page puts it in its sticky bottom bar. */
export function SubmitButton({ play, options, confirmed = false, className }: { play: PlayApi; options: Options; confirmed?: boolean; className?: string }) {
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const label = submitLabel(t, play, options.subphase);
  const myVote = play.masterFree && play.isVote ? (Object.values(play.votes)[0] ?? null) : null; // MASTER_FREE: the only voter is you
  return (
    <>
      <Button className={cn("min-h-11 w-full", className)} disabled={confirmed || !play.ready || play.sending} onClick={() => setOpen(true)}>
        {confirmed ? t("game.bar.confirmed") : label}
      </Button>
      <AlertDialog open={open} onOpenChange={setOpen}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>{t("game.bar.askSubmit", { label })}</AlertDialogTitle>
            <AlertDialogDescription className={play.masterFree ? "sr-only" : undefined}>{t("game.bar.checkChoices")}</AlertDialogDescription>
          </AlertDialogHeader>
          {play.masterFree ? (
            myVote && (
              <p className="text-sm">
                {t("game.bar.youVote")} <strong>{myVote}</strong>
              </p>
            )
          ) : (
            <ul className="list-disc space-y-0.5 pl-5 text-sm">
              {summaryLines(t, play, options).map((line) => (
                <li key={line}>{line}</li>
              ))}
            </ul>
          )}
          <AlertDialogFooter>
            <AlertDialogCancel>{t("common.back")}</AlertDialogCancel>
            <AlertDialogAction
              onClick={() => {
                setOpen(false);
                void play.submit();
              }}
            >
              {label}
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </>
  );
}

export function ActionBar({ play, options, masterFree, players }: { play: PlayApi; options: Options; masterFree: boolean; players: S["GamePlayerResponse"][] }) {
  const { t } = useI18n();
  const noActions = options.actions.length === 0;
  return (
    <div className="space-y-4">
      {/* MASTER_FREE: no chips, you tap on the table and confirm; the line above the table says what to do */}
      {play.error && (
        <Alert variant="destructive">
          <AlertDescription>{play.error}</AlertDescription>
        </Alert>
      )}

      {noActions && !masterFree && <p className="text-muted-foreground">{t("game.noChoice")}</p>}

      {!masterFree && !play.isVote && <NowActing play={play} options={options} players={players} />}
    </div>
  );
}
