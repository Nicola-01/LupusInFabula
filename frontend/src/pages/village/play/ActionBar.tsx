import { Fragment, useState, type CSSProperties } from "react";
import type { RoleName, S } from "@/api/types";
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
import { entryDone, pickAt, playBody, targetsOf, voteBody } from "./playState";
import { nightCalls } from "./masterCalls";
import { PackChoices } from "./PackChoices";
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

const FADE = "animate-in fade-in duration-300 motion-reduce:animate-none";

/**
 * A chosen name in a sentence. Keyed by the name at the call site, so it fades in again when it changes. `token`: a target, shown
 * with its token (the actors' tokens are at the start of the row).
 */
function Chosen({ name, className, token }: { name: string; className?: string; token?: boolean }) {
  if (token)
    return (
      // ml-1 plus the text space before it = the gap-2 after the token; -top-px lines the name up with the sentence
      <span className={cn("relative -top-px ml-1 inline-flex max-w-full items-center gap-2 align-middle", FADE)}>
        <UserToken username={name} size="sm" />
        <b className="min-w-0 break-words">{name}</b>
      </span>
    );
  return <b className={cn(FADE, className)}>{name}</b>;
}

/** One action to choose, as a sentence: "Kevin mauls Bubis", with a blank where a name is missing. Highlighted (in the actor's faction colour) = the one the table taps go to; check = chosen. A pack row (with a master) shows its wolf and attack choices between the heading and the sentence. */
function ActionRow({ play, options, index, color, heading, players }: { play: PlayApi; options: Options; index: number; color: string; heading: string; players: S["GamePlayerResponse"][] }) {
  const { t } = useI18n();
  const { verbLabel } = useLabels();
  const o = options.actions[index];
  const p = pickAt(options, play.picks, index);
  const label = t(`action.${o.type}`);
  const active = play.active === index;
  const done = !p.skip && entryDone(o, p);
  const pack = play.masterPack?.index === index;
  const pickActor = o.actors.length > 1 && !o.collective;
  const who = o.collective ? o.actors : p.actor ? [p.actor] : [];
  const targets = targetsOf(p);
  const blank = <span className={cn("border-b border-dashed border-lf-ink2 text-lf-ink2", FADE)}>{t("game.bar.blank")}</span>;
  return (
    <li
      style={{ "--row": color } as CSSProperties}
      className={cn(
        "flex min-h-11 flex-wrap items-center gap-2 rounded-md px-2 py-1 transition-colors duration-300 motion-reduce:transition-none",
        active && "bg-[color-mix(in_srgb,var(--row)_18%,transparent)] ring-1 ring-(--row)",
      )}
    >
      <div className="w-full">
        <span className="block font-lf-heading text-sm font-bold text-(--row)">{heading}</span>
        {pack && <PackChoices play={play} options={options} index={index} heading={heading} players={players} />}
      </div>
      {!pack && pickActor && (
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
        {who.length > 0 && (pack || !pickActor) && (
          <span className="flex shrink-0 -space-x-2">
            {who.map((w) => (
              <UserToken key={w} username={w} size="sm" />
            ))}
          </span>
        )}
        <span className={cn("min-w-0 break-words", p.skip && "text-lf-ink2")}>
          {who.length > 0
            ? who.map((w, i) => (
                <Fragment key={w}>
                  {i > 0 && ", "}
                  <Chosen name={w} className={pickActor && !pack ? "sr-only" : undefined} />
                </Fragment>
              ))
            : pack && blank}{" "}
          {p.skip ? (
            t(o.type === "VISIT" ? "game.bar.staysHome" : "game.bar.skipped")
          ) : (
            <>
              <span className="text-(--row)">
                {o.collective && o.type === "MAUL" && o.actors.length > 1 ? t("verb.MAUL_MANY") : verbLabel[o.type]}
              </span>{" "}
              {o.targets.length > 0 &&
                (targets.length > 0 ? (
                  // a SWAP reads "x <exchange> y": the two places change
                  o.type === "SWAP" ? (
                    <>
                      <Chosen key={targets[0]} name={targets[0]} token /> <i className="ml-1 fas fa-exchange-alt" aria-hidden="true" />{" "}
                      {targets[1] ? <Chosen key={targets[1]} name={targets[1]} token /> : blank}
                    </>
                  ) : (
                    targets.map((x, i) => (
                      <Fragment key={x}>
                        {i > 0 && ", "}
                        <Chosen name={x} token />
                      </Fragment>
                    ))
                  )
                ) : (
                  blank
                ))}
              {/* a second blank for the second target of an entry that takes two (RAGE, CHARM); a SWAP shows its blank above */}
              {o.count === 2 && o.type !== "SWAP" && targets.length === 1 && <>, {blank}</>}
            </>
          )}
        </span>
      </button>
      <span className="grid w-5 shrink-0 place-items-center">
        {done && (
          <>
            <i className="fas fa-check text-lf-ink" aria-hidden="true" />
            <span className="sr-only">{t("game.bar.chosen")}</span>
          </>
        )}
      </span>
      {!o.required && (
        <Button size="sm" variant="ghost" className="-mr-2 px-2" onClick={() => play.skip(index)}>
          {p.skip ? t("game.bar.undo") : t(o.type === "VISIT" ? "game.bar.stayHome" : "game.bar.skip")}
        </Button>
      )}
    </li>
  );
}

/** A player with nothing to send tonight (or dead): no select, not tappable. The master still calls the role. */
function CallRow({ role, player, dead, color }: { role: RoleName; player: string; dead: boolean; color: string }) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  return (
    <li
      style={{ "--row": color } as CSSProperties}
      className="flex min-h-11 flex-wrap items-center gap-2 rounded-md px-2 py-1 text-lf-ink2"
    >
      <span className="w-full font-lf-heading text-sm font-bold text-(--row)">{roleLabel(role)}</span>
      <span className={cn("inline-flex", dead && "grayscale")}>
        <UserToken username={player} size="sm" />
      </span>
      <span className="min-w-0 flex-1 break-words">
        <b className={cn(dead && "line-through decoration-lf-wax")}>{player}</b>{" "}
        {t(dead ? "call.dead" : "call.idle")}
      </span>
    </li>
  );
}

/** The master's call list, in call order: the role name first on every row (the pack: "Wolves"), then the entries to choose, or the players to call anyway. */
function NowActing({ play, options, players }: { play: PlayApi; options: Options; players: S["GamePlayerResponse"][] }) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  const roles = useRoles();
  const calls = nightCalls(options, players, t);
  if (calls.length === 0) return null;
  return (
    <Panel className="mx-auto w-full max-w-lg p-2">
      <ul aria-label={t("game.nowActing")} className="flex list-none flex-col gap-0.5 p-0">
        {calls.map((c) => {
          if (!("index" in c)) {
            const type = roles?.get(c.role)?.type;
            const color = type ? factionOf(type).color : "var(--lf-ink2)";
            return <CallRow key={`${c.role}-${c.player}`} role={c.role} player={c.player} dead={c.dead} color={color} />;
          }
          const i = c.index;
          const o = options.actions[i];
          const p = pickAt(options, play.picks, i);
          // the colour is the acting player's faction; no visible role (or unknown type) = neutral ink
          const actor = o.collective ? o.actors[0] : (p.actor ?? o.actors[0]);
          const role = players.find((pl) => pl.username === actor)?.role;
          const type = role ? roles?.get(role)?.type : undefined;
          const color = type ? factionOf(type).color : "var(--lf-ink2)";
          const heading = c.role ? roleLabel(c.role) : t("call.wolves");
          return <ActionRow key={i} play={play} options={options} index={i} color={color} heading={heading} players={players} />;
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
        {options.confirmTotal > 0 && (
          <span className="tabular-nums">
            {options.confirmed}/{options.confirmTotal}
          </span>
        )}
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
