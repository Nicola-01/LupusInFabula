import { useEffect, useState } from "react";
import { api } from "@/api/client";
import type { RoleType, S } from "@/api/types";
import { Ornament, PageTitle } from "@/components/lupus";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Skeleton } from "@/components/ui/skeleton";
import { useI18n, type MessageKey } from "@/i18n";
import { RoleBoard } from "./rules/RoleBoard";
import { RulesIndex, useActiveChapter } from "./rules/RulesIndex";
import { RulesText } from "./rules/RulesText";
import "./rules/rules.css";

// Chapter anchors of the sticky index (ids match the sections).
const RULE_CHAPTERS: { id: string; label: MessageKey }[] = [
  { id: "intro", label: "rules.nav.intro" },
  { id: "aim", label: "rules.nav.aim" },
  { id: "preparation", label: "rules.nav.preparation" },
  { id: "game", label: "rules.nav.game" },
  { id: "victory", label: "rules.nav.victory" },
  { id: "roles", label: "rules.nav.roles" },
];
// Stable array: the observer effect must not re-run on every render.
const CHAPTER_IDS = RULE_CHAPTERS.map((c) => c.id);

// Faction order of the roles section (the API returns the groups keyed by type).
const FACTION_ORDER: RoleType[] = ["GOOD", "EVIL", "VICTORY_STEALER", "NEUTRAL"];

export function Rules() {
  const { t } = useI18n();
  const [data, setData] = useState<S["RolesByTypeResponse"] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const active = useActiveChapter(CHAPTER_IDS);

  useEffect(() => {
    api
      .get<S["RolesByTypeResponse"]>("/api/rules/roles")
      .then(setData)
      .catch((e: unknown) => setError(e instanceof Error ? e.message : String(e)));
  }, []);

  const chapters = RULE_CHAPTERS.map((c) => ({ id: c.id, label: t(c.label) }));

  return (
    <div className="relative mx-auto w-full max-w-5xl">
      <aside className="absolute inset-y-0 right-full mr-8 hidden w-52 2xl:block">
        <div className="sticky top-24">
          <nav aria-label={t("rules.chapters")}>
            <RulesIndex chapters={chapters} active={active} />
          </nav>
        </div>
      </aside>

      <div className="flex w-full flex-col gap-8">
        <PageTitle>{t("rules.title")}</PageTitle>

        <RulesText />

        <Ornament />

        <section id="roles" aria-labelledby="roles-title" className="scroll-mt-24 flex flex-col gap-8">
          <div className="text-center">
            <h2 id="roles-title" className="font-lf-title text-3xl font-bold sm:text-4xl">{t("rules.roles")}</h2>
            <Ornament className="mx-auto mt-4 max-w-md" />
          </div>
          <RolesSection data={data} error={error} />
        </section>
      </div>
    </div>
  );
}

/** Loading, error, or one faction block per type. */
function RolesSection({ data, error }: { data: S["RolesByTypeResponse"] | null; error: string | null }) {
  const { t } = useI18n();
  if (error) {
    return (
      <Alert variant="destructive">
        <AlertDescription>{t("rules.error", { message: error })}</AlertDescription>
      </Alert>
    );
  }
  if (!data) {
    return (
      <div className="flex flex-col gap-4" role="status" aria-live="polite">
        <span className="sr-only">{t("rules.loading")}</span>
        <Skeleton className="h-48 w-full" />
        <Skeleton className="h-48 w-full" />
      </div>
    );
  }
  return (
    <>
      {FACTION_ORDER.filter((type) => data.roles[type]?.length).map((type) => (
        <RoleBoard key={type} type={type} roles={data.roles[type]} />
      ))}
    </>
  );
}
