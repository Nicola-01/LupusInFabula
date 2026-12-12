import type { components } from "./schema";
export type S = components["schemas"];
export type RoleName = S["RoleResponse"]["name"];
export type RoleType = S["RoleResponse"]["type"];
