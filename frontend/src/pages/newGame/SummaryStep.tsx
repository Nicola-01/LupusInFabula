import { Check } from "lucide-react";
import type { S } from "@/api/types";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { factionOf, FACTIONS, RoleCard } from "@/components/lupus";
import { pickLang, plural, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { SeatRing } from "./SeatRing";
import { totalOf, type Counts, type Problem, type Role, type SettingName } from "./helpers";

type Props = {
  players: string[];
  roles: Role[];
  counts: Counts;
  settings: S["SettingResponse"][];
  enabled: SettingName[];
  timer: { on: boolean; minutes: number };
  problem: Problem | null;
};

const SECTION_TITLE = "font-lf-heading text-sm font-bold";

/** Last check before "Create village": seating ring, roles by faction, the active options. The backend has the final word. */
export function SummaryStep({ players, roles, counts, settings, enabled, timer, problem }: Props) {
  const { t, lang } = useI18n();
  const { roleLabel, factionLabel, settingLabel } = useLabels();
  const active = settings.filter((s) => enabled.includes(s.name));
  const total = totalOf(counts);

  return (
    <div className="flex flex-col gap-6">
      <section aria-labelledby="new-game-sum-seats" className="flex flex-col gap-3">
        <h3 id="new-game-sum-seats" className={SECTION_TITLE}>
          {t("newGame.summary.seating", { n: players.length })}
        </h3>
        <SeatRing players={players} />
      </section>

      <section aria-labelledby="new-game-sum-roles" className="flex flex-col gap-4">
        <h3 id="new-game-sum-roles" className={SECTION_TITLE}>
          {t("newGame.summary.roles", { cards: plural(t, "newGame.card", total), players: plural(t, "newGame.player", players.length) })}
        </h3>
        {(Object.keys(FACTIONS) as S["RoleResponse"]["type"][]).map((type) => {
          const list = roles.filter((r) => r.type === type && (counts[r.name] ?? 0) > 0);
          if (list.length === 0) return null;
          return (
            <div key={type} className="flex flex-col gap-2 pl-3" style={{ borderLeft: `6px solid ${factionOf(type).color}` }}>
              <h4 className="flex items-center gap-2 text-xs font-bold text-lf-ink2 uppercase">
                <i className={`fas ${factionOf(type).icon}`} aria-hidden="true" />
                {factionLabel[type]}
              </h4>
              <ul className="flex flex-wrap gap-3">
                {list.map((r) => (
                  <li key={r.name} className="flex w-[4.5rem] flex-col items-center gap-1 text-center">
                    <span className="relative">
                      <RoleCard role={r.name} size="sm" decorative />
                      <span className="absolute -top-2 -right-2 rounded-full border-2 border-lf-brass bg-lf-brass px-1 text-[11px] font-bold text-[#1f160f]">
                        ×{counts[r.name]}
                      </span>
                    </span>
                    <span className="w-full truncate text-xs">{roleLabel(r.name)}</span>
                  </li>
                ))}
              </ul>
            </div>
          );
        })}
      </section>

      <section aria-labelledby="new-game-sum-opts" className="flex flex-col gap-2">
        <h3 id="new-game-sum-opts" className={SECTION_TITLE}>
          {t("newGame.step.options")}
        </h3>
        {active.length === 0 && !timer.on ? (
          <p className="text-[15px] text-lf-ink2">{t("newGame.summary.noOptions")}</p>
        ) : (
          <ul className="flex list-disc flex-col gap-1 pl-5 text-[15px]">
            {active.map((s) => (
              <li key={s.name}>
                {settingLabel[s.name]}: {pickLang(s.description, lang)}
              </li>
            ))}
            {timer.on && <li>{t("newGame.summary.timer", { minutes: plural(t, "newGame.minute", timer.minutes) })}</li>}
          </ul>
        )}
      </section>

      {problem ? (
        <Alert variant="destructive">
          <AlertDescription>
            <p>{problem.message}</p>
            {problem.errors && (
              <ul className="list-disc pl-5">
                {Object.entries(problem.errors).map(([field, msg]) => (
                  <li key={field}>
                    {field}: {msg}
                  </li>
                ))}
              </ul>
            )}
          </AlertDescription>
        </Alert>
      ) : (
        <p className="flex items-center gap-2 text-[15px] font-bold text-lf-seal-ok">
          <Check aria-hidden="true" /> {t("newGame.summary.ready")}
        </p>
      )}
    </div>
  );
}
