import { useCallback, useRef, useState, type Dispatch, type KeyboardEvent, type ReactNode, type SetStateAction } from "react";
import type { S } from "@/api/types";
import { UserColorsProvider, UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import { addNames, moveItem, removeNames, swapAround } from "./helpers";
import { SearchPlayer } from "./SearchPlayer";
import { SeatRing } from "./SeatRing";
import { useSeatDrag } from "./useSeatDrag";

type Props = {
  players: string[];
  setPlayers: Dispatch<SetStateAction<string[]>>;
  friends: S["FriendResponse"][];
  me: string;
};

/** Toggle chip: a friend or the user themself (first chip), same look for both. */
function Chip({ name, on, onToggle, children }: { name: string; on: boolean; onToggle: () => void; children?: ReactNode }) {
  return (
    <button
      type="button"
      aria-pressed={on}
      onClick={onToggle}
      className={cn(
        "flex h-10 items-center gap-2 rounded-full border-2 py-1 pr-4 pl-1 text-[15px] transition-colors",
        on ? "border-lf-felt bg-lf-felt text-lf-on-felt" : "border-lf-brass/60 bg-transparent text-lf-ink hover:bg-lf-hl",
      )}
    >
      <UserToken username={name} size="sm" />
      <span>{name}</span>
      {children}
    </button>
  );
}

/** "Who's at the fire?": seating ring (drag, tap + arrows, keys) on the left; on the right, search, then the user and friend chips with "Select all". */
export function PlayersStep({ players, setPlayers, friends, me }: Props) {
  const { t } = useI18n();
  const tableRef = useRef<HTMLDivElement>(null);
  const [selected, setSelected] = useState<string | null>(null);
  const [searchColors, setSearchColors] = useState<Record<string, string | null>>({});
  const addSearchColors = useCallback((c: Record<string, string | null>) => setSearchColors((prev) => ({ ...prev, ...c })), []);
  const N = players.length;
  const sel = selected && players.includes(selected) ? selected : null;

  const friendNames = friends.map((f) => f.username);
  const meOn = players.includes(me);
  const seatedFriends = friendNames.filter((f) => players.includes(f)).length;
  const allFriends = friendNames.length > 0 && seatedFriends === friendNames.length;
  const colors: Record<string, string | null> = { ...searchColors, ...Object.fromEntries(friends.map((f) => [f.username, f.color])) };

  const seat = (name: string, to: number) => {
    setPlayers((list) => moveItem(list, list.indexOf(name), to));
    setSelected(name);
  };
  const nudge = (name: string, dir: -1 | 1) => {
    setSelected(name);
    setPlayers((list) => swapAround(list, list.indexOf(name), dir));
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
    onRemove: remove,
  };

  return (
    <UserColorsProvider value={colors}>
      <div className="grid gap-6 md:grid-cols-[minmax(0,1fr)_minmax(0,1fr)] md:items-start">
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
        </div>

        <div className="flex flex-col gap-5">
          <section className="flex flex-col gap-2">
            <h3 className="text-sm">{t("newGame.players.addOthers")}</h3>
            <SearchPlayer seated={players} onAdd={add} onColors={addSearchColors} />
          </section>

          <section className="flex flex-col gap-2">
            <div className="flex items-baseline justify-between gap-2">
              <h3 className="text-sm">{t("newGame.players.friends")}</h3>
              {friendNames.length > 0 && (
                <button
                  type="button"
                  className="text-sm font-bold text-lf-rubric underline-offset-2 hover:underline"
                  onClick={() => setPlayers((list) => (allFriends ? removeNames(list, friendNames) : addNames(list, friendNames)))}
                >
                  {allFriends ? t("newGame.players.clearAll") : t("newGame.players.selectAll", { n: friendNames.length })}
                </button>
              )}
            </div>
            <ul className="flex flex-wrap gap-2">
              <li>
                <Chip name={me} on={meOn} onToggle={() => (meOn ? remove(me) : add(me))}>
                  <span className={cn("text-sm", meOn ? "opacity-80" : "text-lf-ink2")}>{t("newGame.players.you")}</span>
                </Chip>
              </li>
              {friendNames.map((f) => {
                const on = players.includes(f);
                return (
                  <li key={f}>
                    <Chip name={f} on={on} onToggle={() => (on ? remove(f) : add(f))} />
                  </li>
                );
              })}
            </ul>
            {friendNames.length === 0 && <p className="text-[15px] text-lf-ink2">{t("newGame.players.noFriends")}</p>}
          </section>
        </div>
      </div>
    </UserColorsProvider>
  );
}
