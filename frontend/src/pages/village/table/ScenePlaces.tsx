import { Fragment } from "react";
import { useI18n } from "@/i18n";
import type { Point } from "./geometry";

/**
 * Under the tokens: the empty seat of an away player (at his home; `of`: the seat he is swapped to, named under the
 * rest), a swapped token's ring (not for the away ones, whose home is the empty seat) and the light of a watched one.
 */
export function ScenePlaces({ empties, swapped, lights }: { empties: { username: string; at: Point; kind: "visit" | "invite"; of?: string }[]; swapped: { at: Point; of: string }[]; lights: Point[] }) {
  const { t } = useI18n();
  const pos = (p: Point) => ({ left: `${p.x}%`, top: `${p.y}%` });
  // captions go on the outer side: above for seats in the upper half, below (under the name) otherwise
  const caption = (p: Point, d: number) => ({ left: `${p.x}%`, top: `calc(${p.y}% ${p.y < 50 ? "-" : "+"} ${d}px)` });
  return (
    <>
      {lights.map((p, i) => (
        <span key={`light-${i}`} className="tbl-light" style={pos(p)} aria-hidden="true" />
      ))}
      {empties.map(({ username, at, kind, of }) => {
        const up = at.y < 50;
        return (
          <Fragment key={username}>
            <span className="tbl-place" style={pos(at)} aria-hidden="true">
              <i className="fas fa-door-open" />
            </span>
            <span className="tbl-cap tbl-cap-faded" style={caption(at, up ? 38 : 47)} aria-hidden="true">{username}</span>
            <span className="tbl-cap tbl-cap-it" style={caption(at, up ? 52 : 62)} aria-hidden="true">{t(kind === "visit" ? "game.scene.out" : "game.scene.atInn")}</span>
            {of && <span className="tbl-cap tbl-cap-it" style={caption(at, up ? 66 : 76)} aria-hidden="true">{t("game.scene.placeOf", { name: of })}</span>}
          </Fragment>
        );
      })}
      {swapped.map(({ at, of }, i) => (
        <Fragment key={`swap-${i}`}>
          <span className="tbl-place tbl-place-swap" style={pos(at)} aria-hidden="true" />
          <span className="tbl-cap tbl-cap-it" style={caption(at, at.y < 50 ? 40 : 48)} aria-hidden="true">{t("game.scene.placeOf", { name: of })}</span>
        </Fragment>
      ))}
    </>
  );
}
