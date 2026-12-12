import type { ReactNode } from "react";
import type { LucideIcon } from "lucide-react";
import { Panel } from "@/components/lupus";

// Layout pieces shared by the English and Italian rulebook (the text itself is in RulesTextEn / RulesTextIt).
export const TEXT = "text-[17px] leading-relaxed";

/** Chapter heading in the Cinzel style of the rules. */
export function ChapterTitle({ id, children }: { id?: string; children: ReactNode }) {
  return <h2 id={id} className="mb-3 font-lf-title text-xl font-bold">{children}</h2>;
}

/** Plain chapter: title and text in a parchment panel (section gives the landmark and anchor). */
export function Chapter({ id, title, children }: { id: string; title: ReactNode; children: ReactNode }) {
  return (
    <section id={id} aria-labelledby={`${id}-title`} className="scroll-mt-24">
      <Panel className="p-6 sm:p-8">
        <ChapterTitle id={`${id}-title`}>{title}</ChapterTitle>
        {children}
      </Panel>
    </section>
  );
}

/** Night / Day / Voting sub-chapter with its icon. */
export function SubChapter({ id, title, Icon, children }: { id: string; title: string; Icon: LucideIcon; children: ReactNode }) {
  return (
    <section id={id} aria-labelledby={`${id}-title`} className="scroll-mt-24 border-2 border-lf-brass bg-lf-paper p-5 sm:p-6">
      <h3 id={`${id}-title`} className="flex items-center gap-2 font-lf-heading text-lg font-bold text-lf-rubric">
        <Icon className="size-5 text-lf-brass" aria-hidden="true" />
        {title}
      </h3>
      <div className="mt-3 flex flex-col gap-3 text-[16px] leading-relaxed">{children}</div>
    </section>
  );
}

/** Dialogue lines of an example, one per list item. */
export function Lines({ head, lines }: { head: string; lines: string[] }) {
  return (
    <>
      <p className="italic text-lf-ink2">{head}</p>
      <ul className="list-disc space-y-1 pl-6">
        {lines.map((t) => <li key={t}>{t}</li>)}
      </ul>
    </>
  );
}
