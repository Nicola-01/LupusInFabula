import { useState, type ReactNode } from "react";
import type { S } from "@/api/types";
import { RoleIcon, UserToken } from "@/components/lupus";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import { pickAt } from "./playState";
import { ATTACK_ROLE } from "./packState";
import type { PlayApi } from "./usePlay";

type Options = S["ActionsResponse"];

// both groups: quiet, in the row's faction colour, no solid brass
const CHOICE =
  "h-11 gap-2 rounded-md border-lf-brass/40 bg-transparent px-3 text-base text-lf-ink2 transition-colors duration-300 motion-reduce:transition-none hover:bg-lf-hl hover:text-lf-ink data-[state=on]:border-(--row) data-[state=on]:bg-[color-mix(in_srgb,var(--row)_24%,transparent)] data-[state=on]:text-lf-ink";

/** Collapses its content (grid rows 0fr to 1fr, opacity); closed = inert, so its buttons cannot be reached. */
function Reveal({ open, children }: { open: boolean; children: ReactNode }) {
  return (
    <div
      inert={!open}
      className={cn(
        "grid transition-[grid-template-rows,opacity] duration-300 ease-out motion-reduce:transition-none",
        open ? "grid-rows-[1fr] opacity-100" : "grid-rows-[0fr] opacity-0",
      )}
    >
      <div className="min-h-0 overflow-hidden">{children}</div>
    </div>
  );
}

/**
 * The pack's choices under its row heading: the wolf (a toggle per wolf when there are several) and the attack (when that wolf has
 * several). Open only while the row is active; collapsed otherwise, the sentence below stays.
 */
export function PackChoices({
  play,
  options,
  index,
  heading,
  players,
}: {
  play: PlayApi;
  options: Options;
  index: number;
  heading: string;
  players: S["GamePlayerResponse"][];
}) {
  const { t } = useI18n();
  const o = options.actions[index];
  const p = pickAt(options, play.picks, index);
  const active = play.active === index;
  const pickWolf = o.actors.length > 1 && !o.collective;

  // the attacks of the chosen wolf stay while the box closes; a new list replaces them
  const attacks = play.masterPack?.attacks ?? [];
  const attacksKey = attacks.join("|");
  const [seen, setSeen] = useState({ key: attacksKey, list: attacks });
  if (attacks.length > 1 && seen.key !== attacksKey) setSeen({ key: attacksKey, list: attacks });

  if (!pickWolf && seen.list.length < 2) return null;

  return (
    <Reveal open={active}>
      <div className="px-1 pt-3 pb-1">
        {pickWolf && (
          <ToggleGroup
            type="single"
            variant="outline"
            spacing={2}
            className="w-full flex-wrap"
            aria-label={t("game.bar.who", { label: heading })}
            value={p.actor ?? ""}
            onValueChange={(v) => play.chooseActor(index, v || null)}
          >
            {o.actors.map((w) => {
              const role = players.find((pl) => pl.username === w)?.role;
              return (
                <ToggleGroupItem key={w} value={w} className={CHOICE}>
                  <UserToken username={w} size="sm" />
                  <span>{w}</span>
                  {role && <RoleIcon role={role} />}
                </ToggleGroupItem>
              );
            })}
          </ToggleGroup>
        )}
        <Reveal open={attacks.length > 1}>
          {/* the click is read on the item (Radix reports the chosen one as ""); keyed by the list so the box fades when it changes */}
          <div key={seen.list.join()} className="mt-2 animate-in fade-in duration-300 motion-reduce:animate-none">
            <ToggleGroup
              type="single"
              variant="outline"
              spacing={2}
              className="w-full flex-wrap"
              value={play.masterPack?.attack ?? ""}
              aria-label={t("game.attack.label")}
            >
              {seen.list.map((a) => (
                <ToggleGroupItem key={a} value={a} onClick={() => play.chooseMasterAttack(a)} className={CHOICE}>
                  <RoleIcon role={ATTACK_ROLE[a]} />
                  {a === "MAUL" ? t("game.attack.normal") : t(`action.${a}`)}
                </ToggleGroupItem>
              ))}
            </ToggleGroup>
          </div>
        </Reveal>
      </div>
    </Reveal>
  );
}
