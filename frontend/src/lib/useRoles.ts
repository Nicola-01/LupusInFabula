import { useEffect, useState } from "react";
import { api } from "@/api/client";
import type { RoleName, S } from "@/api/types";

export type RoleMap = Map<RoleName, S["RoleResponse"]>;

// One GET per app: the promise is shared by every caller (module-level cache).
let cache: Promise<RoleMap> | null = null;

function loadRoles(): Promise<RoleMap> {
  cache ??= api
    .get<S["RolesByTypeResponse"]>("/api/rules/roles")
    .then((data) => new Map(Object.values(data.roles).flat().map((r) => [r.name, r])))
    .catch((e: unknown) => {
      cache = null; // a failed GET is retried by the next caller
      throw e;
    });
  return cache;
}

/** All roles keyed by API name (faction = role.type). `roles` is null while loading or after an error. */
export function useRolesResult(): { roles: RoleMap | null; error: unknown } {
  const [result, setResult] = useState<{ roles: RoleMap | null; error: unknown }>({ roles: null, error: null });
  useEffect(() => {
    let active = true;
    loadRoles().then(
      (roles) => active && setResult({ roles, error: null }),
      (error: unknown) => {
        console.error("Roles not loaded", error);
        if (active) setResult({ roles: null, error });
      },
    );
    return () => {
      active = false;
    };
  }, []);
  return result;
}

/** The role map, or null while loading or after an error (the next mount retries). */
export function useRoles(): RoleMap | null {
  return useRolesResult().roles;
}
