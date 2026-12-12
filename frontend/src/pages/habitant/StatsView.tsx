import { useEffect, useState } from "react";
import type { S } from "@/api/types";
import { factionOf, Ornament } from "@/components/lupus";
import { useRoles } from "@/lib/useRoles";
import { useLabels } from "@/lib/labels";
import { useI18n } from "@/i18n";
import NumberFlow, { type Format } from "@number-flow/react";
import { summarize } from "@/pages/habitant/helpers";

type RoleStat = S["RoleStatResponse"];

const STRIPES = "repeating-linear-gradient(45deg, rgba(0,0,0,.22) 0 3px, transparent 3px 7px)";

/** Summary figures and wins/losses per role, inside the games panel (no frame of its own). */
export function StatsView({ stats }: { stats: S["StatisticResponse"] }) {
  const { t } = useI18n();
  const { played, wins } = summarize(stats.roles);

  return (
    <>
      <dl
        aria-label={t("habitant.stats.summary")}
        className="grid grid-cols-2 gap-y-4 sm:grid-cols-4 sm:divide-x sm:divide-lf-brass/50 motion-safe:animate-in motion-safe:fade-in motion-safe:slide-in-from-bottom-2 duration-500"
      >
        <Stat label={t("habitant.stats.gamesPlayed")} value={played} />
        <Stat label={t("habitant.stats.wins")} value={wins} />
        <Stat
          label={t("habitant.stats.winRate")}
          value={played === 0 ? null : wins / played}
          format={{ style: "percent", maximumFractionDigits: 0 }}
        />
        <Stat label={t("habitant.stats.asMaster")} value={stats.mastered} />
      </dl>

      <Ornament />

      <section aria-labelledby="roles-title" className="flex flex-col gap-4">
        <h2 id="roles-title" className="font-lf-heading text-xl font-semibold text-lf-rubric">
          {t("habitant.stats.byRole")}
        </h2>
        <RoleBars roles={stats.roles} />
      </section>
    </>
  );
}

function Stat({ label, value, format }: { label: string; value: number | null; format?: Format }) {
  const [shown, setShown] = useState(0);
  // Intentional animation trigger: sets state in an effect so the count starts from 0 after first paint.
  useEffect(() => {
    const id = requestAnimationFrame(() => setShown(value ?? 0));
    return () => cancelAnimationFrame(id);
  }, [value]);
  return (
    <div className="flex flex-col-reverse items-center gap-1 text-center">
      <dt className="text-sm text-lf-ink2">{label}</dt>
      <dd className="font-lf-title text-4xl">{value === null ? "—" : <NumberFlow value={shown} format={format} />}</dd>
    </div>
  );
}

function RoleBars({ roles }: { roles: RoleStat[] }) {
  const { t } = useI18n();
  const factions = useRoles();
  if (roles.length === 0) return <p className="italic text-lf-ink2">{t("habitant.stats.noGames")}</p>;

  // faction colour from the role catalogue; brass until the catalogue has loaded
  const colorOf = (role: RoleStat["role"]) => {
    const type = factions?.get(role)?.type;
    return type ? factionOf(type).color : "var(--lf-brass)";
  };
  const sorted = [...roles].sort((a, b) => b.played - a.played);
  const max = Math.max(...sorted.map((r) => r.played));
  return (
    <>
      <ul className="flex flex-col gap-3">
        {sorted.map((r, i) => (
          <RoleBar key={`${r.role}-${r.faction}`} stat={r} max={max} color={colorOf(r.role)} index={i} />
        ))}
      </ul>
      <p className="text-sm text-lf-ink2">{t("habitant.stats.legend")}</p>
    </>
  );
}

function RoleBar({ stat, max, color, index }: { stat: RoleStat; max: number; color: string; index: number }) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  const losses = stat.played - stat.wins;
  const name = roleLabel(stat.role);
  return (
    <li className="grid grid-cols-[8.5rem_minmax(0,1fr)_auto] items-center gap-3 text-sm">
      <span className="font-lf-heading font-semibold truncate whitespace-nowrap" title={name}>{name}</span>
      <div
        role="img"
        aria-label={t("habitant.stats.barAria", { role: name, wins: stat.wins, losses })}
        className="flex h-6 overflow-hidden rounded-[2px] border border-lf-ink2 bg-lf-page-stripe"
      >
        <div
          className="flex h-full w-full origin-left motion-safe:animate-[lf-grow_700ms_cubic-bezier(.2,.8,.2,1)_both]"
          style={{ animationDelay: `${index * 60}ms` }}
        >
          <div style={{ width: `${(stat.wins / max) * 100}%`, backgroundColor: color }} />
          <div style={{ width: `${(losses / max) * 100}%`, backgroundColor: color, backgroundImage: STRIPES }} />
        </div>
      </div>
      <span className="text-right tabular-nums whitespace-nowrap">{t("habitant.stats.wl", { wins: stat.wins, losses })}</span>
    </li>
  );
}
