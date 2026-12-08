import { X } from "lucide-react";
import { useCallback, useRef, useState, type Dispatch, type KeyboardEvent, type SetStateAction } from "react";
import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { UserColorsProvider } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { addNames, moveItem, removeNames } from "./helpers";
import { SearchPlayer } from "./SearchPlayer";
import { SeatRing } from "./SeatRing";
import { useSeatDrag } from "./useSeatDrag";

type Props = {
  players: string[];
  setPlayers: Dispatch<SetStateAction<string[]>>;
  friends: S["FriendResponse"][];
  me: string;
};

const ROW = "flex min-h-12 items-center gap-3 border-b border-dashed border-[rgba(92,70,48,.4)] text-base last:border-0";

/** "Who's at the fire?": seating ring (drag, tap + arrows, keys), friends with "Select all", search, "Add me". */
export function PlayersStep({ players, setPlayers, friends, me }: Props) {
  const { t } = useI18n();
  const tableRef = useRef<HTMLDivElement>(null);
  const [selected, setSelected] = useState<string | null>(null);
  const [searchColors, setSearchColors] = useState<Record<string, string | null>>({});
  const addSearchColors = useCallback((c: Record<string, string | null>) => setSearchColors((prev) => ({ ...prev, ...c })), []);
  const N = players.length;
  const sel = selected && players.includes(selected) ? selected : null;

  const friendNames = friends.map((f) => f.username);
  const seatedFriends = friendNames.filter((f) => players.includes(f)).length;
  const allFriends = friendNames.length > 0 && seatedFriends === friendNames.length;
  const someFriends = seatedFriends > 0 && !allFriends;
  const colors: Record<string, string | null> = { ...searchColors, ...Object.fromEntries(friends.map((f) => [f.username, f.color])) };

  const seat = (name: string, to: number) => {
    setPlayers((list) => moveItem(list, list.indexOf(name), to));
    setSelected(name);
  };
  const nudge = (name: string, dir: -1 | 1) => {
    setSelected(name);
    setPlayers((list) => {
      const from = list.indexOf(name);
      return moveItem(list, from, (from + dir + list.length) % list.length);
    });
  };
  const add = (name: string) => setPlayers((list) => addNames(list, [name]));
  const remove = (name: string) => {
    setPlayers((list) => removeNames(list, [name]));
    setSelected(null);
  };

  const { drag, onPress, consumeDragClick } = useSeatDrag(tableRef, N, seat);

  const onKey = (e: KeyboardEvent, name: string) => {
    if (e.key === "ArrowLeft" || e.key === "ArrowUp") {
      e.preventDefault();
      nudge(name, -1);
    } else if (e.key === "ArrowRight" || e.key === "ArrowDown") {
      e.preventDefault();
      nudge(name, 1);
    } else if (e.key === "Delete" || e.key === "Backspace") {
      e.preventDefault();
      remove(name);
    }
  };

  const handlers = {
    onPress,
    onTap: (name: string) => {
      if (!consumeDragClick()) setSelected((s) => (s === name ? null : name));
    },
    onKey,
    onNudge: nudge,
  };

  return (
    <UserColorsProvider value={colors}>
      <div className="flex flex-col gap-6">
        <div className="flex flex-col items-center gap-3">
          <SeatRing players={players} handlers={handlers} selected={sel} drag={drag} tableRef={tableRef} />
          <p aria-live="polite" className="text-center text-[15px] text-lf-ink2">
            {sel ? (
              <>
                <b className="text-lf-ink">{sel}</b> · {t("newGame.seatOf", { n: players.indexOf(sel) + 1, total: N })}
              </>
            ) : (
              t("newGame.players.hint", { n: N })
            )}
          </p>
          {sel && (
            <Button type="button" variant="outline" className="h-11 gap-2 px-4" onClick={() => remove(sel)}>
              <X aria-hidden="true" /> {t("newGame.players.remove", { name: sel })}
            </Button>
          )}
        </div>

        <div className="flex flex-col">
          <h3 className="mb-1 text-sm">{t("newGame.players.friends")}</h3>
          {friendNames.length > 0 && (
            <label className={`${ROW} font-bold`}>
              <Checkbox
                className="size-6 border-2 border-lf-brass bg-lf-paper data-[state=checked]:border-lf-felt data-[state=checked]:bg-lf-felt"
                checked={allFriends ? true : someFriends ? "indeterminate" : false}
                onCheckedChange={(v) =>
                  setPlayers((list) => (v ? addNames(list, friendNames) : removeNames(list, friendNames)))
                }
              />
              <span>{t("newGame.players.selectAll", { n: friendNames.length })}</span>
            </label>
          )}
          {friendNames.length === 0 && <p className="text-[15px] text-lf-ink2">{t("newGame.players.noFriends")}</p>}
          {friendNames.map((f) => (
            <label key={f} className={ROW}>
              <Checkbox
                className="size-6 border-2 border-lf-brass bg-lf-paper data-[state=checked]:border-lf-felt data-[state=checked]:bg-lf-felt"
                checked={players.includes(f)}
                onCheckedChange={(v) => (v ? add(f) : remove(f))}
              />
              <span>{f}</span>
            </label>
          ))}
        </div>

        <div className="flex flex-col gap-2">
          <h3 className="text-sm">{t("newGame.players.addOthers")}</h3>
          <SearchPlayer seated={players} onAdd={add} onColors={addSearchColors} />
          <Button type="button" variant="outline" className="h-11" disabled={players.includes(me)} onClick={() => add(me)}>
            {t("newGame.players.addMe")}
          </Button>
        </div>
      </div>
    </UserColorsProvider>
  );
}
