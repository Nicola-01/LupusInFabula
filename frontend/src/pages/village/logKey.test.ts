import { describe, expect, it } from "vitest";
import type { S } from "@/api/types";
import { groupVotes } from "./logKey";

type Log = S["LogEntryResponse"];
const log = (type: Log["type"], actor: string | null, target: string | null): Log =>
  ({ round: 1, phase: "DAY", subphase: "VOTE", type, actor, actors: actor ? [actor] : [], target, blocked: null, seenWolf: null }) as Log;

describe("groupVotes", () => {
  it("merges votes on the same target, most voted first, other lines kept in order", () => {
    const grouped = groupVotes([
      log("VOTE", "anna", "carl"),
      log("VOTE", "bob", "carl"),
      log("VOTE", "eva", "dina"),
      log("MAUL", null, "fabio"),
    ]);
    expect(grouped.map((g) => [g.log.target, g.actors])).toEqual([
      ["carl", ["anna", "bob"]],
      ["dina", ["eva"]],
      ["fabio", []],
    ]);
    expect(grouped[2].log.type).toBe("MAUL");
  });
});
