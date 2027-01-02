import { UserToken } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";
import type { Note } from "./roleNotes";

const ICON: Record<Note["kind"], string> = { charmCount: "fa-music", youAreCharmed: "fa-music", hunted: "fa-gavel", bet: "fa-dice", points: "fa-feather-alt" };

/** The private notes of the viewer's role, one line each, above the actions. Nothing when there are none. */
export function RoleNotes({ notes }: { notes: Note[] }) {
  const { t } = useI18n();
  if (notes.length === 0) return null;
  return (
    <ul className="m-0 mb-3 list-none space-y-1.5 p-0 text-sm">
      {notes.map((note, i) => (
        <li key={i} className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <i className={cn("fas w-4 text-center text-lf-ink2", ICON[note.kind])} aria-hidden="true" />
          {note.kind === "charmCount" && <span>{t("game.marks.charmedCount", { done: note.done, total: note.total })}</span>}
          {note.kind === "charmCount" && note.free.length > 0 && (
            <>
              <span className="text-lf-rubric">{t("game.marks.free")}</span>
              {note.free.map((name) => (
                <span key={name} className="inline-flex items-center gap-1.5">
                  <UserToken username={name} size="sm" />
                  <b className="font-lf-heading">{name}</b>
                </span>
              ))}
            </>
          )}
          {note.kind === "youAreCharmed" && <span>{t("game.marks.youAreCharmed")}</span>}
          {note.kind === "hunted" && <span>{t("game.marks.hunted", { name: note.name })}</span>}
          {note.kind === "bet" && <span>{t("game.marks.bet", { name: note.name })}</span>}
          {note.kind === "points" && <span>{t("game.marks.points", { done: note.done, needed: note.needed })}</span>}
        </li>
      ))}
    </ul>
  );
}
