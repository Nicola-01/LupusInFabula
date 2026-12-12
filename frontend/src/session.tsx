import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { api, ApiError } from "@/api/client";
import type { S } from "@/api/types";

// undefined = still loading, null = not logged in
type Session = S["SessionResponse"] | null | undefined;
// error = the last refresh failed for a reason other than 401 (server unreachable, 5xx)
type SessionContextValue = { session: Session; error: Error | null; refresh: () => Promise<void> };

const SessionContext = createContext<SessionContextValue | null>(null);

const toError = (e: unknown) => (e instanceof Error ? e : new Error(String(e)));

/** Never rejects: a failure is stored in `error`, so callers can await it without a try/catch. */
export function SessionProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session>(undefined);
  const [error, setError] = useState<Error | null>(null);

  const refresh = useCallback(async () => {
    try {
      setSession(await api.get<S["SessionResponse"]>("/api/session"));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        setSession(null);
        setError(null);
      } else {
        setError(toError(e));
      }
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  const value = useMemo(() => ({ session, error, refresh }), [session, error, refresh]);
  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionContextValue {
  const ctx = useContext(SessionContext);
  if (!ctx) throw new Error("useSession must be used inside SessionProvider");
  return ctx;
}
