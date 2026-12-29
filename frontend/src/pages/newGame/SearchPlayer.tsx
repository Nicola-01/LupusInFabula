import { Plus, Search } from "lucide-react";
import { useEffect, useState, type FormEvent } from "react";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Match } from "@/components/lupus";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useI18n } from "@/i18n";

const SEARCH_DELAY_MS = 250;

/** Add any username by typing it, with suggestions from GET /user/search/{text}. The backend checks the name on create. */
export function SearchPlayer({
  seated,
  onAdd,
  onColors,
}: {
  seated: string[];
  onAdd: (name: string) => void;
  onColors?: (c: Record<string, string | null>) => void;
}) {
  const { t } = useI18n();
  const [text, setText] = useState("");
  const [hits, setHits] = useState<string[]>([]);
  const query = text.trim();

  useEffect(() => {
    if (!query) return;
    let active = true; // ignore a response for a query the user has already changed
    const timer = setTimeout(() => {
      api
        .get<S["PlayerSearchResponse"][]>(`/user/search/${encodeURIComponent(query)}`)
        .then((list) => {
          if (!active) return;
          setHits(list.map((p) => p.username));
          onColors?.(Object.fromEntries(list.map((p) => [p.username, p.color])));
        })
        .catch(() => active && setHits([])); // suggestions are optional: the typed name still works
    }, SEARCH_DELAY_MS);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [query, onColors]);

  // the old hits stay visible, narrowed to the new query, until its response arrives (no flicker while typing)
  const suggestions = query
    ? hits.filter((u) => !seated.includes(u) && u.toLowerCase().includes(query.toLowerCase()))
    : [];

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (!query) return;
    onAdd(query);
    setText("");
    setHits([]);
  };

  return (
    <div className="flex flex-col gap-2">
      <form className="flex gap-2" onSubmit={submit}>
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-lf-ink2" aria-hidden="true" />
          <Input
            type="search"
            value={text}
            placeholder={t("newGame.search.placeholder")}
            aria-label={t("newGame.search.label")}
            className="h-11 border-2 border-lf-brass bg-lf-paper pl-9 text-base text-lf-ink placeholder:text-lf-ink2"
            onChange={(e) => setText(e.target.value)}
          />
        </div>
        <Button type="submit" variant="outline" className="h-11" disabled={!query}>
          {t("newGame.search.add")}
        </Button>
      </form>
      {suggestions.length > 0 && (
        <ul aria-label={t("newGame.search.suggestions")} className="rounded-sm border-2 border-lf-brass bg-lf-paper">
          {suggestions.map((u) => (
            <li key={u}>
              <button
                type="button"
                aria-label={t("newGame.search.addUser", { name: u })}
                className="flex min-h-11 w-full items-center gap-2 border-b border-dashed border-[rgba(92,70,48,.4)] px-3 text-left text-base text-lf-ink last:border-0 hover:bg-lf-hl"
                onClick={() => {
                  onAdd(u);
                  setText("");
                  setHits([]);
                }}
              >
                <Plus className="size-4" aria-hidden="true" />
                <Match text={u} query={query} />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
