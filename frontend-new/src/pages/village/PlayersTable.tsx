import type { S } from "@/api/types";
import { RoleIcon, UserToken, FACTIONS } from "@/components/lupus";
import { useRoles } from "@/lib/useRoles";
import { cn } from "@/lib/utils";
import { useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";

type Player = S["GamePlayerResponse"];

/** One seat: token, name, role with its faction colour, and alive/dead state. */
function PlayerRow({ player, me, factionColor }: { player: Player; me?: string; factionColor?: string }) {
  const { t } = useI18n();
  const { roleLabel, subphaseLabel } = useLabels();
  return (
    <li
      className={cn(
        "flex flex-wrap items-center gap-3 rounded-sm border border-lf-brass border-l-[6px] bg-lf-paper p-2 text-lf-ink",
        player.dead && "opacity-60",
      )}
      style={factionColor ? { borderLeftColor: factionColor } : undefined}
    >
      <span className="w-6 text-center font-lf-heading text-sm text-lf-ink2">{player.seat}</span>
      <UserToken username={player.username} size="sm" />
      <span className="min-w-0 flex-1 truncate font-bold">
        {player.username}
        {player.username === me && <span className="font-normal text-lf-ink2"> ({t("game.you")})</span>}
      </span>
      <span className="flex items-center gap-1.5 text-sm">
        {player.role ? (
          <>
            <RoleIcon role={player.role} />
            {roleLabel(player.role)}
          </>
        ) : (
          <span className="text-lf-ink2">{t("game.hidden")}</span>
        )}
      </span>
      <span className={cn("text-sm", player.dead && "basis-full")}>
        {player.dead ? (
          <>
            <i className="fas fa-skull me-1" aria-hidden="true" />
            {t("game.players.dead")}
            {player.deathSubphase && (
              <span className="text-lf-ink2">
                {" "}
                · {t("game.players.death", { round: player.deathRound ?? "", subphase: subphaseLabel[player.deathSubphase] })}
              </span>
            )}
          </>
        ) : (
          t("game.players.alive")
        )}
      </span>
    </li>
  );
}

export function PlayersTable({ players, me }: { players: Player[]; me?: string }) {
  const roles = useRoles();

  return (
    <ul className="flex flex-col gap-2">
      {players.map((p) => {
        const type = p.role ? roles?.get(p.role)?.type : undefined;
        return (
          <PlayerRow
            key={p.seat}
            player={p}
            me={me}
            factionColor={type ? FACTIONS[type]?.color : undefined}
          />
        );
      })}
    </ul>
  );
}
