import type { S } from "@/api/types";
import { RoleIcon, UserToken, FACTIONS } from "@/components/lupus";
import { useRoles } from "@/lib/useRoles";
import { cn } from "@/lib/utils";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

type Player = S["GamePlayerResponse"];

/** One seat as a compact line: token, name (and death line), role on its faction colour. */
function PlayerRow({ player, me, factionColor, covered }: { player: Player; me?: string; factionColor?: string; covered: boolean }) {
  const { t } = useI18n();
  const { roleLabel } = useLabels();
  return (
    <li className={cn("flex items-center gap-2 py-1.5 text-lf-ink", player.dead && "opacity-[.55]")}>
      <span className="w-5 shrink-0 text-center font-lf-heading text-sm text-lf-ink2">{player.seat}</span>
      <UserToken username={player.username} size="sm" />
      <span className="flex min-w-0 flex-1 items-baseline gap-2">
        <span className="truncate font-bold">
          {player.username}
          {player.username === me && <span className="font-normal text-lf-ink2"> ({t("game.you")})</span>}
        </span>
        {player.dead && (
          <span className="shrink-0 text-xs text-lf-ink2">
            <i className="fas fa-skull me-1" aria-hidden="true" />
            <span className="sr-only">{t("game.players.dead")} </span>
            {player.deathRound !== null && player.deathRound !== undefined &&
              (player.deathSubphase === "NIGHT"
                ? t("game.title.night", { round: player.deathRound })
                : t("game.story.day", { round: player.deathRound }))}
          </span>
        )}
      </span>
      {/* role and "Hidden" share one grid cell and flip into each other (500ms, like the table cards) */}
      <span className="grid shrink-0 justify-items-end text-sm [perspective:300px] *:col-start-1 *:row-start-1">
        {player.role && (
          <span
            aria-hidden={covered}
            className={cn("flex items-center gap-1.5 transition-[opacity,transform] duration-500 motion-reduce:transition-none", covered && "[transform:rotateX(90deg)] opacity-0")}
            style={factionColor ? { color: factionColor } : undefined}
          >
            <RoleIcon role={player.role} />
            {roleLabel(player.role)}
          </span>
        )}
        <span
          aria-hidden={!!player.role && !covered}
          className={cn("italic text-lf-ink2 transition-[opacity,transform] duration-500 motion-reduce:transition-none", player.role && !covered && "[transform:rotateX(90deg)] opacity-0")}
        >
          {t("game.hidden")}
        </span>
      </span>
    </li>
  );
}

export function PlayersTable({ players, me, covered = false }: { players: Player[]; me?: string; covered?: boolean }) {
  const roles = useRoles();

  return (
    <ul className="flex flex-col divide-y divide-lf-brass/30">
      {players.map((p) => {
        const type = p.role ? roles?.get(p.role)?.type : undefined;
        return (
          <PlayerRow
            key={p.seat}
            player={p}
            me={me}
            factionColor={type ? FACTIONS[type]?.color : undefined}
            covered={covered}
          />
        );
      })}
    </ul>
  );
}
