import type { S } from "@/api/types";
import { UserToken } from "@/components/lupus";
import { Badge } from "@/components/ui/badge";
import { useI18n } from "@/i18n";

type Log = S["LogEntryResponse"];

// violet for the charm, AA in both themes
const VIOLET = "border-[#6b3fa0] bg-[#e7dcf8] text-[#4b2a7a] dark:border-[#6b3fa0] dark:bg-[#3a2a55] dark:text-[#e0d0ff]";

/** A username with its token, for the lists of the outcome line. */
function Name({ name }: { name: string }) {
  return (
    <span className="inline-flex items-center gap-1.5">
      <UserToken username={name} size="sm" />
      <b className="font-lf-heading">{name}</b>
    </span>
  );
}

/** The private outcome of a power: where it landed, the empty house, the invitation, the score, the charm, the disguise, who watched or was tracked. Shown only when the server sent it. */
export function LogOutcome({ entry }: { entry: Pick<Log, "type" | "target" | "landedOn" | "outcome" | "seen" | "blocked"> }) {
  const { t } = useI18n();
  const { type, landedOn, outcome, seen } = entry;
  const worked = entry.blocked !== true && outcome === null;
  return (
    <>
      {landedOn !== null && (
        <span className="inline-flex items-center gap-1.5">
          <span className="text-sm text-lf-rubric">{t("game.log.landedOn")}</span>
          <UserToken username={landedOn} size="sm" />
          <b className="font-lf-heading">{landedOn}</b>
        </span>
      )}
      {outcome === "NOBODY_HOME" && (
        <Badge variant="outline">
          <i className="fas fa-door-open" aria-hidden="true" />
          {t("game.log.nobodyHome")}
        </Badge>
      )}
      {outcome === "INVITED" && (
        <Badge variant="outline">
          <i className="fas fa-beer" aria-hidden="true" />
          {t("game.log.invited")}
        </Badge>
      )}
      {outcome === "SCORED" && (
        <Badge variant="outline">
          <i className="fas fa-feather-alt" aria-hidden="true" />
          {t("game.log.scored")}
        </Badge>
      )}
      {type === "CHARM" && worked && (
        <Badge variant="outline" className={VIOLET}>
          <i className="fas fa-music" aria-hidden="true" />
          {t("game.seat.charmed")}
        </Badge>
      )}
      {type === "DISGUISE" && worked && (
        <Badge variant="outline">
          <i className="fas fa-theater-masks" aria-hidden="true" />
          {t("game.log.opposite")}
        </Badge>
      )}
      {seen !== null && type === "WATCH" && (
        <span className="flex basis-full flex-wrap items-center gap-x-2 gap-y-1 text-sm text-lf-ink">
          {seen.length === 0 ? (
            <span className="text-lf-rubric">{t("game.log.visitedByNone")}</span>
          ) : (
            <>
              <span className="text-lf-rubric">{t(seen.length === 1 ? "game.log.visitedBy" : "game.log.visitedByMany")}</span>
              {seen.map((name) => <Name key={name} name={name} />)}
            </>
          )}
        </span>
      )}
      {seen !== null && type === "TRACK" && (
        <span className="flex basis-full flex-wrap items-center gap-x-2 gap-y-1 text-sm text-lf-ink">
          {seen.length === 0 ? (
            <span className="text-lf-rubric">{t("game.log.wentNowhere")}</span>
          ) : (
            <>
              <span className="text-lf-rubric">{t("game.log.wentTo")}</span>
              {seen.map((name) => <Name key={name} name={name} />)}
            </>
          )}
        </span>
      )}
    </>
  );
}
