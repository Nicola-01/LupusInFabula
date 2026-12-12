import { useEffect, useState } from "react";
import { Panel } from "@/components/lupus/Panel";

/** Id of the last section that entered the reading band (upper-middle of the viewport). */
export function useActiveChapter(ids: string[]): string | null {
  const [active, setActive] = useState<string | null>(null);

  useEffect(() => {
    const els = ids.map((id) => document.getElementById(id)).filter((el): el is HTMLElement => el !== null);
    const observer = new IntersectionObserver(
      (entries) => {
        for (const e of entries) if (e.isIntersecting) setActive(e.target.id);
      },
      { rootMargin: "-20% 0px -70% 0px" },
    );
    els.forEach((el) => observer.observe(el));
    return () => observer.disconnect();
  }, [ids]);

  return active;
}

/** Vertical list of chapter links; the one being read is highlighted. */
export function RulesIndex({ chapters, active }: { chapters: { id: string; label: string }[]; active: string | null }) {
  return (
    <Panel className="flex flex-col gap-1 p-3">
      <ul className="flex list-none flex-col gap-1">
        {chapters.map((c) => {
          const current = c.id === active;
          return (
            <li key={c.id}>
              <a
                href={`#${c.id}`}
                aria-current={current ? "location" : undefined}
                className={`block rounded-sm border-l-4 px-3 py-1.5 font-lf-heading tracking-wider text-lf-ink no-underline hover:bg-lf-hl focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none ${current ? "border-lf-brass bg-lf-hl font-bold" : "border-transparent"}`}
              >
                {c.label}
              </a>
            </li>
          );
        })}
      </ul>
    </Panel>
  );
}
