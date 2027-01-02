import { describe, expect, it } from "vitest";
import { nightScene, type SceneRow, seatMarks } from "./nightScene";

// One log row for the tests: the actor acts on the target.
const row = (type: SceneRow["type"], actor: string | null, target: string | null, extra: Partial<SceneRow> = {}): SceneRow => ({
  type,
  actor,
  actors: actor ? [actor] : [],
  target,
  ...extra,
});

describe("nightScene: swap", () => {
  it("takes the two targets of the two SWAP rows of one actor", () => {
    const scene = nightScene([row("SWAP", "Dario", "Anna"), row("SWAP", "Dario", "Elena")]);
    expect(scene.swap).toEqual(["Anna", "Elena"]);
    expect(scene.arrows).toEqual([{ from: "Anna", to: "Elena", tone: "brass", both: true, place: true, icon: "fa-exchange-alt" }]);
  });

  it("is null with one SWAP row, or when one of them is blocked", () => {
    expect(nightScene([row("SWAP", "Dario", "Anna")]).swap).toBeNull();
    const scene = nightScene([row("SWAP", "Dario", "Anna"), row("SWAP", "Dario", "Elena", { blocked: true })]);
    expect(scene.swap).toBeNull();
    // a lone SWAP row draws a normal arrow
    expect(scene.arrows).toEqual([{ from: "Dario", to: "Anna", tone: "evil" }, { from: "Dario", to: "Elena", tone: "evil" }]);
  });

  it("draws the attack redirected by the swap to the chosen player's place", () => {
    const scene = nightScene([
      row("SWAP", "Dario", "Anna"),
      row("SWAP", "Dario", "Elena"),
      row("MAUL", "Marta", "Anna", { landedOn: "Elena" }),
    ]);
    expect(scene.arrows).toContainEqual({ from: "Marta", to: "Anna", tone: "evil", place: true });
  });

  it("seen by a wolf (no SWAP rows, landedOn null): a plain arrow and nothing else", () => {
    const scene = nightScene([row("MAUL", "Marta", "Anna", { landedOn: null })]);
    expect(scene).toEqual({ swap: null, away: [], absent: [], trails: [], watched: [], disguised: [], arrows: [{ from: "Marta", to: "Anna", tone: "evil" }] });
  });
});

describe("nightScene: moves out of home", () => {
  it("a visit moves the visitor to the host", () => {
    const scene = nightScene([row("VISIT", "Carla", "Irene", { outcome: null })]);
    expect(scene.away).toEqual([{ username: "Carla", host: "Irene", kind: "visit" }]);
    expect(scene.arrows).toEqual([]); // drawn as the movement
  });

  it("a visit to an empty house: she does not move, the house is absent", () => {
    const scene = nightScene([row("VISIT", "Carla", "Irene", { outcome: "NOBODY_HOME" })]);
    expect(scene.away).toEqual([]);
    expect(scene.absent).toEqual(["Irene"]);
    expect(scene.arrows).toEqual([{ from: "Carla", to: "Irene", tone: "evil", place: true, miss: true }]);
  });

  it("a blocked visit does not move", () => {
    const scene = nightScene([row("VISIT", "Carla", "Irene", { blocked: true, outcome: null })]);
    expect(scene.away).toEqual([]);
    expect(scene.arrows).toEqual([{ from: "Carla", to: "Irene", tone: "evil" }]);
  });

  it("a visit to oneself is no movement", () => {
    expect(nightScene([row("VISIT", "Carla", "Carla", { outcome: null })]).away).toEqual([]);
  });

  it("an INVITE row moves the invitee to the host", () => {
    const scene = nightScene([row("INVITE", "Fabio", "Dario", { outcome: null })]);
    expect(scene.away).toEqual([{ username: "Dario", host: "Fabio", kind: "invite" }]);
    expect(scene.arrows).toEqual([]);
  });

  it("an invited mark without an INVITE row moves the invitee, once", () => {
    expect(nightScene([], [{ owner: "Fabio", target: "Dario" }]).away).toEqual([{ username: "Dario", host: "Fabio", kind: "invite" }]);
    const both = nightScene([row("INVITE", "Fabio", "Dario")], [{ owner: "Fabio", target: "Dario" }]);
    expect(both.away).toHaveLength(1);
  });

  it("an invite wins over a visit of the same username", () => {
    const scene = nightScene([row("VISIT", "Dario", "Irene", { outcome: null })], [{ owner: "Fabio", target: "Dario" }]);
    expect(scene.away).toEqual([{ username: "Dario", host: "Fabio", kind: "invite" }]);
  });

  it("an invited action is faint and does not move", () => {
    const scene = nightScene([row("VISIT", "Carla", "Irene", { outcome: "INVITED" })]);
    expect(scene.away).toEqual([]);
    expect(scene.arrows).toEqual([{ from: "Carla", to: "Irene", tone: "evil", faint: true }]);
  });
});

describe("nightScene: trails and watch", () => {
  it("WATCH: each seen name walks to the target", () => {
    const scene = nightScene([row("WATCH", "Irene", "Anna", { seen: ["Carla"] })]);
    expect(scene.trails).toEqual([{ from: "Carla", to: "Anna" }]);
    expect(scene.watched).toEqual([{ username: "Anna", icon: "watch" }]);
  });

  it("TRACK: the target walks to each seen name", () => {
    const scene = nightScene([row("TRACK", "Irene", "Luca", { seen: ["Carla"] })]);
    expect(scene.trails).toEqual([{ from: "Luca", to: "Carla" }]);
    expect(scene.watched).toEqual([{ username: "Luca", icon: "track" }]);
  });

  it("seen [] draws no trail but still watches; seen null (blocked) draws and watches nothing", () => {
    expect(nightScene([row("WATCH", "Irene", "Anna", { seen: [] })])).toMatchObject({ trails: [], watched: [{ username: "Anna", icon: "watch" }] });
    expect(nightScene([row("WATCH", "Irene", "Anna", { seen: null, blocked: true })])).toMatchObject({ trails: [], watched: [] });
  });

  it("skips a trail equal to a movement already drawn", () => {
    const scene = nightScene([row("WATCH", "Irene", "Irene", { seen: ["Carla"] }), row("VISIT", "Carla", "Irene", { outcome: null })]);
    expect(scene.trails).toEqual([]);
  });

  it("does not watch an invited tracker", () => {
    expect(nightScene([row("WATCH", "Irene", "Anna", { seen: [], outcome: "INVITED" })]).watched).toEqual([]);
  });
});

describe("nightScene: disguise, arrows of the rest", () => {
  it("DISGUISE shows the disguised on the table only when it is not blocked", () => {
    expect(nightScene([row("DISGUISE", "Irene", "Fabio", { outcome: null })]).disguised).toEqual(["Fabio"]);
    expect(nightScene([row("DISGUISE", "Irene", "Fabio", { blocked: true, outcome: null })]).disguised).toEqual([]);
  });

  it("LAST_CHANCE draws no arrow; VOTE is ink; CHARM is charm; SCORED has a feather", () => {
    const scene = nightScene([
      row("LAST_CHANCE", "Anna", "Bruno"),
      row("VOTE", "Anna", "Bruno"),
      row("CHARM", "Irene", "Anna"),
      row("POINT", "Luca", "Gino", { outcome: "SCORED" }),
    ]);
    expect(scene.arrows).toEqual([
      { from: "Anna", to: "Bruno", tone: "ink" },
      { from: "Irene", to: "Anna", tone: "charm" },
      { from: "Luca", to: "Gino", tone: "evil", icon: "fa-feather-alt" },
    ]);
  });

  it("a row with no visible actor draws no arrow", () => {
    expect(nightScene([row("PLAGUE", null, "Anna")]).arrows).toEqual([]);
  });

  it("absent: a NOBODY_HOME target that is not away; the real target when redirected", () => {
    expect(nightScene([row("MAUL", "Marta", "Anna", { outcome: "NOBODY_HOME", landedOn: "Elena" })]).absent).toEqual(["Elena"]);
  });
});

describe("seatMarks", () => {
  const seats = [
    { username: "Anna", dead: false, role: "SEER" },
    { username: "Bruno", dead: true, role: "VULTURE" },
    { username: "Carla", dead: false, role: "PIPER" },
  ];
  const mark = (type: "CHARMED" | "HUNTED" | "BET" | "POINT" | "INVITED", owner: string | null, target: string, round = 1) => ({ type, owner, target, round });

  it("CHARMED only on a living target; HUNTED and BET on dead or alive", () => {
    const marks = seatMarks([mark("CHARMED", "Carla", "Anna"), mark("CHARMED", "Carla", "Bruno"), mark("HUNTED", "Carla", "Bruno"), mark("BET", "Carla", "Anna")], null, seats);
    expect(marks).toEqual({ Anna: { charmed: true, bet: true }, Bruno: { hunted: true } });
  });

  it("drops the marks after the given round", () => {
    const marks = seatMarks([mark("CHARMED", "Carla", "Anna", 3)], null, seats, 2);
    expect(marks).toEqual({});
    expect(seatMarks([mark("CHARMED", "Carla", "Anna", 3)], null, seats, 3).Anna.charmed).toBe(true);
  });

  it("the vulture gets its points, also 0, when the game has them", () => {
    expect(seatMarks([mark("POINT", "Bruno", "Anna")], 2, seats).Bruno).toEqual({ points: { done: 1, needed: 2 } });
    expect(seatMarks([], 2, seats).Bruno).toEqual({ points: { done: 0, needed: 2 } });
    expect(seatMarks([mark("POINT", "Bruno", "Anna")], null, seats)).toEqual({});
  });

  it("INVITED marks draw no seat mark", () => {
    expect(seatMarks([mark("INVITED", "Anna", "Bruno")], null, seats)).toEqual({});
  });
});
