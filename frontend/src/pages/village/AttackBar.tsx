import { RoleIcon, UserToken } from "@/components/lupus";
import { Button } from "@/components/ui/button";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import type { RoleName } from "@/api/types";
import { useI18n } from "@/i18n";
import type { PackAttack } from "./play/packState";

// each attack wears the icon of the role it belongs to
const ATTACK_ROLE: Record<PackAttack, RoleName> = { MAUL: "WOLF", EXPLORE: "EXPLORER", RAGE: "BERSERKER" };

/**
 * The second row of the instruction bar (MASTER_FREE pack): who attacks on the left, how on the right. The filled attack is the one
 * of the wolf who attacks; the mates' suggestions are their tokens on the edge of the attack, so the buttons never change size.
 */
export function AttackBar({
  wolf,
  attacks,
  attack,
  suggestedBy,
  locked,
  onChoose,
  onChangeWolf,
}: {
  wolf: string | null;
  /** The attacks to choose from; empty when that wolf has only one. */
  attacks: PackAttack[];
  attack: PackAttack | null;
  /** For each attack, the members who chose it. */
  suggestedBy: Record<string, string[]>;
  locked: boolean;
  onChoose: (attack: PackAttack) => void;
  onChangeWolf?: () => void;
}) {
  const { t } = useI18n();
  return (
    <div className="mx-auto -mt-4 flex w-full max-w-[620px] flex-wrap items-center gap-x-6 gap-y-3 border-b border-lf-brass/70 px-3 py-3">
      {wolf && (
        <div className="flex min-w-0 items-center gap-3">
          <UserToken username={wolf} />
          <div className="flex min-w-0 flex-col items-start">
            <p className="max-w-full truncate font-lf-heading text-base leading-tight font-bold text-lf-ink">{t("game.attack.by", { wolf })}</p>
            {onChangeWolf && (
              <Button variant="link" className="h-auto p-0 text-sm text-lf-ink2 underline underline-offset-4 hover:text-lf-ink" onClick={onChangeWolf}>
                {t("game.attack.changeWolf")}
              </Button>
            )}
          </div>
        </div>
      )}
      {attacks.length > 1 && (
        // the filled attack is the lead's: Radix reports a click on it as a deselection (""), so the click is read on the item and a mate can suggest it again
        <ToggleGroup
          type="single"
          variant="outline"
          spacing={0}
          value={attack ?? ""}
          disabled={locked}
          aria-label={t("game.attack.label")}
          className="grow basis-72"
        >
          {attacks.map((a) => {
            const mates = (suggestedBy[a] ?? []).filter((m) => m !== wolf);
            return (
              <ToggleGroupItem
                key={a}
                value={a}
                onClick={() => onChoose(a)}
                className="relative h-11 flex-1 gap-2 border-lf-brass px-3 text-base text-lf-ink hover:bg-lf-hl hover:text-lf-ink data-[state=on]:bg-lf-brass data-[state=on]:text-lf-ink data-[state=on]:opacity-100 dark:data-[state=on]:text-lf-paper"
              >
                <RoleIcon role={ATTACK_ROLE[a]} />
                {a === "MAUL" ? t("game.attack.normal") : t(`action.${a}`)}
                {mates.length > 0 && (
                  <span className="absolute -top-2.5 right-2 flex -space-x-1">
                    {mates.map((m) => (
                      <UserToken key={m} username={m} size="xs" />
                    ))}
                  </span>
                )}
              </ToggleGroupItem>
            );
          })}
        </ToggleGroup>
      )}
    </div>
  );
}
