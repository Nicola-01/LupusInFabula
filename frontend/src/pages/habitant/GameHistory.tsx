import { Link } from "react-router";
import type { S } from "@/api/types";
import { useLabels } from "@/lib/labels";
import { useI18n } from "@/i18n";
import { RoleIcon } from "@/components/lupus";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";
import { duration } from "@/pages/habitant/helpers";

/** Finished games of one player, newest first as the API sends them. */
export function GameHistory({ logs }: { logs: S["UserGameResponse"][] }) {
  const { t } = useI18n();
  const { roleLabel, formatDate } = useLabels();
  if (logs.length === 0) return <p className="italic text-lf-ink2">{t("habitant.history.empty")}</p>;
  const columns = [
    t("habitant.history.village"),
    t("habitant.history.role"),
    t("habitant.history.players"),
    t("habitant.history.played"),
    t("habitant.history.duration"),
    t("habitant.history.rounds"),
    t("habitant.history.outcome"),
  ];

  return (
    <Table>
      <TableHeader>
        <TableRow className="border-b-2 border-lf-brass hover:bg-transparent">
          {columns.map((c) => (
            <TableHead key={c} className="font-lf-heading text-[13px] tracking-wide text-lf-ink">
              {c}
            </TableHead>
          ))}
        </TableRow>
      </TableHeader>
      <TableBody>
        {logs.map((g, i) => (
          <TableRow
            key={g.publicId}
            className="border-lf-brass/40 motion-safe:animate-in motion-safe:fade-in motion-safe:slide-in-from-left-2 duration-300 fill-mode-both"
            style={{ animationDelay: `${Math.min(i, 15) * 40}ms` }}
          >
            <TableCell>
              <Link to={`/village/${g.publicId}`} className="font-mono text-[13px] underline decoration-lf-brass underline-offset-4">
                {g.publicId}
              </Link>
            </TableCell>
            <TableCell>
              <span className="inline-flex items-center gap-2">
                <RoleIcon role={g.role} className="text-lf-brass" />
                {roleLabel(g.role)}
              </span>
            </TableCell>
            <TableCell className="tabular-nums">{g.players}</TableCell>
            <TableCell>{formatDate(g.startedAt)}</TableCell>
            <TableCell>{duration(g.startedAt, g.endedAt)}</TableCell>
            <TableCell className="tabular-nums">{g.rounds}</TableCell>
            <TableCell>
              <Outcome won={g.won} delay={Math.min(i, 15) * 40 + 150} />
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  );
}

// Victory: green ribbon. Defeat: small wax seal.
function Outcome({ won, delay }: { won: boolean; delay: number }) {
  const { t } = useI18n();
  const motion = "motion-safe:animate-in motion-safe:zoom-in-75 duration-300 fill-mode-both";
  if (won) {
    return (
      <span
        className={`inline-flex w-24 items-center justify-center gap-1 bg-lf-seal-ok px-4 py-0.5 text-sm font-bold text-lf-seal-ok-text [clip-path:polygon(0_0,100%_0,calc(100%-8px)_50%,100%_100%,0_100%,8px_50%)] ${motion}`}
        style={{ animationDelay: `${delay}ms` }}
      >
        {t("habitant.history.victory")}
      </span>
    );
  }
  return (
    <span
      className={`inline-flex w-24 items-center justify-center rounded-[48%_52%_50%_50%] bg-lf-wax px-2.5 py-0.5 text-sm font-bold text-lf-wax-text shadow-[inset_0_0_0_1.5px_rgba(212,178,90,.4)] ${motion}`}
      style={{ animationDelay: `${delay}ms` }}
    >
      {t("habitant.history.defeat")}
    </span>
  );
}
