import { useRef, useState } from "react";
import { ChevronLeft, ChevronRight } from "lucide-react";
import type { S } from "@/api/types";
import { RoleCard, RoleIcon } from "@/components/lupus";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { useLabels } from "@/lib/labels";
import { pickLang, useI18n } from "@/i18n";

type Role = S["RoleResponse"];

/** One role: pinned card picture, then the note with name, description and winner. */
function RoleSlide({ role }: { role: Role }) {
  const { t, lang } = useI18n();
  const { roleLabel, winnerLabel } = useLabels();
  return (
    <li className="flex w-full shrink-0 snap-center flex-col items-center gap-5 px-2 py-2 sm:flex-row sm:justify-center sm:gap-8">
      <div className="relative w-[55%] max-w-[180px] -rotate-[1.5deg] sm:w-[200px] sm:max-w-none">
        <span className="rules-pin absolute -top-2 left-1/2 z-10 -translate-x-1/2" aria-hidden="true" />
        <RoleCard role={role.name} decorative className="w-full" />
      </div>
      <div className="lf-paper relative w-full max-w-sm rotate-1 p-5 sm:max-w-md">
        <span className="rules-pin absolute -top-2 left-4 z-10" aria-hidden="true" />
        <h4 className="flex items-center gap-2 pr-2 font-lf-title text-xl font-bold uppercase">
          <RoleIcon role={role.name} className="text-lf-brass" />
          {roleLabel(role.name)}
        </h4>
        <p className="mt-2 text-[15px] leading-relaxed">{pickLang(role.description, lang)}</p>
        <p className="mt-4 font-lf-heading text-[15px]">
          {t("rules.winsWith")} <strong className="font-bold">{winnerLabel[role.withWhoWins]}</strong>
        </p>
      </div>
    </li>
  );
}

/** Horizontal scroll-snap list of role slides with prev/next buttons. */
export function RoleCarousel({ label, roles }: { label: string; roles: Role[] }) {
  const { t } = useI18n();
  const track = useRef<HTMLUListElement>(null);
  // Index of the slide currently in view, kept in sync with the native scroll (swipe, arrow keys, buttons).
  const [index, setIndex] = useState(0);
  const goTo = (i: number) => track.current?.scrollTo({ left: i * track.current.clientWidth, behavior: "smooth" });
  // wraps around: next on the last role goes back to the first, prev on the first goes to the last
  const step = (dir: 1 | -1) => goTo((index + dir + roles.length) % roles.length);

  return (
    <div role="region" aria-roledescription="carousel" aria-label={t("rules.carousel", { faction: label })} className="px-3 py-3 sm:px-5">
      <div className="flex items-center gap-2">
        <Button variant="outline" size="icon-lg" className="size-11 shrink-0 rounded-full border-2 border-lf-brass bg-lf-paper text-lf-ink shadow-md hover:bg-lf-hl active:not-aria-[haspopup]:translate-y-0" aria-label={t("rules.prevRole")} onClick={() => step(-1)}>
          <ChevronLeft aria-hidden="true" />
        </Button>
        <ul
          ref={track}
          tabIndex={0}
          aria-label={t("rules.carouselScroll", { faction: label })}
          onScroll={(e) => {
            const el = e.currentTarget;
            setIndex(Math.round(el.scrollLeft / el.clientWidth));
          }}
          className="flex min-w-0 flex-1 snap-x snap-mandatory list-none overflow-x-auto overscroll-x-contain [scrollbar-width:none] motion-safe:scroll-smooth focus-visible:ring-[3px] focus-visible:ring-lf-focus focus-visible:outline-none"
        >
          {roles.map((role) => (
            <RoleSlide key={role.name} role={role} />
          ))}
        </ul>
        <Button variant="outline" size="icon-lg" className="size-11 shrink-0 rounded-full border-2 border-lf-brass bg-lf-paper text-lf-ink shadow-md hover:bg-lf-hl active:not-aria-[haspopup]:translate-y-0" aria-label={t("rules.nextRole")} onClick={() => step(1)}>
          <ChevronRight aria-hidden="true" />
        </Button>
      </div>
      {roles.length > 1 && (
        <div className="mt-3 flex justify-center gap-2">
          {roles.map((role, i) => (
            <button
              key={role.name}
              type="button"
              aria-label={t("rules.goToRole", { n: i + 1, total: roles.length })}
              aria-current={i === index ? "true" : undefined}
              onClick={() => goTo(i)}
              className={cn("size-2.5 rounded-full border border-lf-brass transition-colors focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-lf-focus", i === index ? "bg-lf-brass" : "bg-lf-paper")}
            />
          ))}
        </div>
      )}
    </div>
  );
}
