import { useCallback, useEffect, useState } from "react";
import { api, ApiError } from "@/api/client";

// one GET per section: data stays null while loading; reload() repeats the GET
// status is the HTTP status of the failed GET (e.g. 404), null otherwise
export function useGet<T>(path: string, enabled: boolean) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState<number | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    if (!enabled) return;
    let active = true; // ignore a response that arrives after the path changed
    setData(null);
    setError(null);
    setStatus(null);
    api
      .get<T>(path)
      .then((d) => active && setData(d))
      .catch((e: unknown) => {
        if (!active) return;
        setError(e instanceof Error ? e.message : String(e));
        setStatus(e instanceof ApiError ? e.status : null);
      });
    return () => {
      active = false;
    };
  }, [path, enabled, version]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);

  return { data, error, status, reload };
}
