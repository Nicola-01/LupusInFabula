import type { S } from "@/api/types";
import { useGet } from "@/lib/useGet";
import { Skeleton } from "@/components/ui/skeleton";
import { Ornament, Panel } from "@/components/lupus";
import { ErrorNote } from "@/pages/habitant/Section";
import { StatsView } from "@/pages/habitant/StatsView";
import { GameHistory } from "@/pages/habitant/GameHistory";
import { useI18n } from "@/i18n";

/** Statistics and game history of one player (both GETs are independent), in one panel. */
export function PlayerHistory({ username }: { username: string }) {
  const { t } = useI18n();
  const stats = useGet<S["StatisticResponse"]>(`/user/${encodeURIComponent(username)}/statistic`, true);
  const logs = useGet<S["UserGameResponse"][]>(`/user/${encodeURIComponent(username)}/logs`, true);

  return (
    <Panel className="flex flex-col gap-6">
      {stats.error ? (
        <ErrorNote message={stats.error} />
      ) : stats.data ? (
        <StatsView stats={stats.data} />
      ) : (
        <Skeleton className="h-40 w-full" />
      )}

      <Ornament />

      <section aria-labelledby="games-title" className="flex flex-col gap-4">
        <h2 id="games-title" className="font-lf-heading text-xl font-semibold text-lf-rubric">
          {t("habitant.history.title")}
        </h2>
        {logs.error ? (
          <ErrorNote message={logs.error} />
        ) : logs.data ? (
          <GameHistory logs={logs.data} />
        ) : (
          <Skeleton className="h-24 w-full" />
        )}
      </section>
    </Panel>
  );
}
