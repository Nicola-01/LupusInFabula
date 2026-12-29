import { useState } from "react";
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
import { type Option, type Pick, isActionEntry, pickAt, playBody, voteBody } from "./playState";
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

/** "anna → carl", "pick", "skipped": what the chip says about the entry. */
function chipText(t: TranslateFn, o: Option, p: Pick): string {
  if (p.skip) return t("game.bar.skipped");
  // a collective MAUL: the whole pack, no designated wolf to choose
  const who = o.collective ? o.actors.join(", ") : o.actors.length === 1 ? o.actors[0] : (p.actor ?? "");
  const what = o.targets.length === 0 ? "" : p.target ? t("game.bar.arrowTarget", { target: p.target }) : t("game.bar.pick");
  return [who, what].filter(Boolean).join(" ") || t("game.bar.pick");
}

function ActionChip({ play, options, index }: { play: PlayApi; options: Options; index: number }) {
  const { t } = useI18n();
  const o = options.actions[index];
  const p = pickAt(options, play.picks, index);
  const label = t(`action.${o.type}`);
  return (
    <div
      className={cn(
        "flex shrink-0 items-center gap-2 rounded-full border px-3 py-1.5 text-sm",
        play.active === index && "border-primary ring-2 ring-primary/40",
      )}
    >
      <button
        type="button"
        aria-pressed={play.active === index}
        onClick={() => play.selectEntry(index)}
        className="whitespace-nowrap"
      >
        <span className="font-semibold">{label}</span> <span>{chipText(t, o, p)}</span>
      </button>
      {o.actors.length > 1 && !o.collective && (
        <ChoiceSelect
          label={t("game.bar.who", { label })}
          placeholder={t("game.bar.whoPlaceholder")}
          value={p.actor ?? ""}
          items={o.actors}
          onChange={(actor) => play.chooseActor(index, actor)}
        />
      )}
      {!o.required && (
        <Button size="sm" variant="ghost" onClick={() => play.skip(index)}>
          {p.skip ? t("game.bar.undo") : t("game.bar.skip")}
        </Button>
      )}
    </div>
  );
}

function NowActing({ play, options }: { play: PlayApi; options: Options }) {
  const { t } = useI18n();
  const indexes = options.actions.flatMap((o, i) => (isActionEntry(o, options.subphase) ? [i] : []));
  if (indexes.length === 0) return null;
  return (
    <div role="group" aria-label={t("game.nowActing")} className="-mx-4 flex gap-2 overflow-x-auto px-4 pb-1">
      {indexes.map((i) => (
        <ActionChip key={i} play={play} options={options} index={i} />
      ))}
    </div>
  );
}

function PlagueBlock({ play, option, index, masterFree }: { play: PlayApi; option: Option; index: number; masterFree: boolean }) {
  const { t } = useI18n();
  const [actor, setActor] = useState(option.actors.length === 1 ? option.actors[0] : "");
  const [target, setTarget] = useState("");
  return (
    <section className="space-y-3 rounded-md border p-4">
      <h3 className="font-bold">{t("action.PLAGUE")}</h3>
      <div className="flex flex-col gap-2 sm:flex-row sm:items-center">
        <ChoiceSelect label={t("game.bar.spreaderLabel")} placeholder={t("game.bar.spreader")} value={actor} items={option.actors} onChange={setActor} />
        <ChoiceSelect label={t("game.bar.infectedLabel")} placeholder={t("game.bar.infected")} value={target} items={option.targets} onChange={setTarget} />
      </div>
      <Button
        variant="outline"
        disabled={play.sending || !actor || !target}
        onClick={() => play.sendPlague(index, actor, target)}
      >
        {masterFree ? t("game.bar.reportInfected") : t("game.bar.infectedSpoke")}
      </Button>
    </section>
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

export function ActionBar({ play, options, masterFree }: { play: PlayApi; options: Options; masterFree: boolean }) {
  const { t } = useI18n();
  // the plague is a night action (in the form), a day report below the table
  const plagues = options.actions.flatMap((o, i) => (o.type === "PLAGUE" && options.subphase !== "NIGHT" ? [{ o, i }] : []));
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

      {!masterFree && !play.isVote && <NowActing play={play} options={options} />}

      {plagues.map(({ o, i }) => (
        <PlagueBlock key={`${i}-${o.actors}-${o.targets}`} play={play} option={o} index={i} masterFree={masterFree} />
      ))}

      {options.plagueReports.length > 0 && (
        <ul className="space-y-1 text-sm text-muted-foreground">
          {options.plagueReports.map((r) => (
            <li key={r.target}>{t("game.bar.reports", { target: r.target, reports: r.reports, needed: r.needed })}</li>
          ))}
        </ul>
      )}
    </div>
  );
}
