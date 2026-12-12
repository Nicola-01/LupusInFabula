import type { CSSProperties } from "react";
import type { RoleName, RoleType } from "@/api/types";
import { pickLang, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { useRoles } from "@/lib/useRoles";
import { cn } from "@/lib/utils";
import { factionOf } from "./Faction";
import { RoleIcon } from "./RoleIcon";
import { useFitText } from "./useFitText";

// Drawn role card (variant A3 "Parchment, illuminated window" for lg/md, variant A for sm).
// Colours and depth helpers are copied from the mock (src/mocks/cards/fx.ts): the mocks are not imported.

/** Metallic brass for the outer frame, the medallion rings and the ornaments. */
const BRASS = "linear-gradient(135deg, #f1d488 0%, #c9a24a 30%, #8a6a22 60%, #d9b55e 100%)";

/** Paper: edge vignette over the existing stripe. */
const PAPER: CSSProperties = {
  backgroundImage:
    "radial-gradient(ellipse at center, transparent 55%, rgba(60,40,10,.18) 100%), repeating-linear-gradient(45deg, var(--lf-page-stripe) 0 1px, transparent 1px 8px)",
};

/** Logo file in public/media (wolf head in red). */
const WOLF = "/media/logo_wolf_sm.svg";

/** Use an SVG as a mask so a CSS background (e.g. BRASS) shows through its shape. */
const maskStyle = (url: string): CSSProperties => {
  const mask = `url(${url}) center/contain no-repeat`;
  return { WebkitMask: mask, mask };
};

export type CardSize = "lg" | "md" | "sm";

// Card width per size; callers override it with className (cn uses tailwind-merge).
const CARD_WIDTH: Record<CardSize, string> = { lg: "w-52", md: "w-36", sm: "w-10" };
const ICON: Record<CardSize, string> = { lg: "text-3xl", md: "text-xl", sm: "text-base" };
// Fixed grid rows so the art and text rows are the same height on every card.
const ROWS: Record<"lg" | "md", string> = {
  lg: "grid-rows-[auto_minmax(0,9fr)_minmax(0,6fr)_auto]",
  md: "grid-rows-[auto_minmax(0,1fr)_auto]",
};
const STARS = "radial-gradient(rgba(255,255,255,.35) 1px, transparent 1.5px)";
const SHADOW = "shadow-[0_2px_6px_rgba(0,0,0,.35)]";
const CORNERS = ["left-1 top-1", "right-1 top-1", "bottom-1 left-1", "bottom-1 right-1"];
const STRIPE: CSSProperties = {
  backgroundImage: "repeating-linear-gradient(45deg, var(--lf-page-stripe) 0 1px, transparent 1px 8px)",
};
const FRAME = "pointer-events-none absolute inset-[3px] rounded-[6px] border border-lf-brass";

function Divider() {
  return (
    <div className="flex items-center gap-1" aria-hidden="true">
      <span className="h-px flex-1 bg-lf-brass" />
      <span className="size-1.5 rotate-45 bg-lf-brass" />
      <span className="h-px flex-1 bg-lf-brass" />
    </div>
  );
}

/** Role card face. Decorative: no role and no label (the caller names the card). */
export function RoleCard({
  role,
  size = "lg",
  decorative = false,
  className,
}: {
  role: RoleName;
  size?: CardSize;
  decorative?: boolean;
  className?: string;
}) {
  const roles = useRoles();
  const info = roles?.get(role);
  const f = factionOf(info?.type as RoleType);
  const { roleLabel, factionLabel } = useLabels();
  const { lang } = useI18n();
  const name = roleLabel(role);
  const description = info ? pickLang(info.shortDescription, lang) : "";
  const faction = info ? factionLabel[info.type] : "";
  const a11y = {
    role: decorative ? undefined : "img",
    "aria-label": decorative ? undefined : name,
    "aria-hidden": decorative ? ("true" as const) : undefined,
  };
  // Hooks before the sm early return. Unused on sm (no element gets the refs).
  const nameRef = useFitText<HTMLSpanElement>(9, size === "lg" ? 18 : 14, name);
  const descRef = useFitText<HTMLParagraphElement>(8, 15, description);

  if (size === "sm") {
    return (
      <div
        {...a11y}
        className={cn(
          "relative flex aspect-[5/7] flex-col items-center gap-2 rounded-[10px] border-2 border-lf-brass bg-lf-paper p-1 text-lf-ink shadow-[0_2px_6px_rgba(0,0,0,.35)]",
          CARD_WIDTH.sm,
          className,
        )}
        style={STRIPE}
      >
        <span aria-hidden="true" className={FRAME} />
        <div
          className="@container overflow-hidden my-auto flex aspect-square w-[85%] items-center justify-center rounded-full"
          style={{ backgroundColor: f.color, color: f.ink }}
        >
          <RoleIcon role={role} className="text-[52cqw] leading-none" />
        </div>
      </div>
    );
  }

  return (
    <div
      {...a11y}
      className={cn("relative aspect-[5/7] rounded-[11px] p-[3px]", SHADOW, CARD_WIDTH[size], className)}
      style={{ background: BRASS }}
    >
      <div className={cn("relative grid h-full overflow-hidden rounded-[8px] bg-lf-paper text-lf-ink", ROWS[size])} style={PAPER}>
        <div className="flex min-w-0 items-center justify-center gap-1.5 px-3 pt-2">
          <i className={cn("fas text-[11px]", f.icon)} aria-hidden="true" style={{ color: f.color }} />
          <span ref={nameRef} className="min-w-0 truncate font-lf-heading font-bold">
            {name}
          </span>
          <i className={cn("fas text-[11px]", f.icon)} aria-hidden="true" style={{ color: f.color }} />
        </div>
        <div className="flex min-h-0 justify-center py-2">
          <div className="h-full w-[85%] rounded-t-full rounded-b-md p-[2px]" style={{ background: BRASS }}>
            <div
              className="flex size-full items-center justify-center overflow-hidden rounded-t-full rounded-b-[4px]"
              style={{
                backgroundImage: `${STARS}, linear-gradient(180deg, color-mix(in srgb, ${f.color} 75%, white) 0%, ${f.color} 60%, color-mix(in srgb, ${f.color} 65%, black) 100%)`,
                backgroundSize: "10px 10px, auto",
                boxShadow: "inset 0 0 12px rgba(0,0,0,.35)",
              }}
            >
              <div className="flex aspect-square w-[60%] items-center justify-center rounded-full p-[3px]" style={{ background: BRASS }}>
                <div className="flex size-full items-center justify-center rounded-full bg-lf-paper" style={{ color: f.color }}>
                  <RoleIcon role={role} className={ICON[size]} />
                </div>
              </div>
            </div>
          </div>
        </div>
        {size === "lg" && (
          <div className="flex min-h-0 flex-col gap-1 overflow-hidden px-3 pt-1">
            <Divider />
            <p ref={descRef} className="min-h-0 flex-1 overflow-hidden font-lf-body leading-snug text-lf-ink2">{description}</p>
          </div>
        )}
        <div
          className="flex items-center justify-center gap-1.5 whitespace-nowrap pb-2 pt-1 text-[11px] font-bold"
          style={{ color: f.color }}
        >
          <span className="h-px w-4" style={{ backgroundColor: f.color }} />
          <i className={cn("fas", f.icon)} aria-hidden="true" />
          {faction}
          <span className="h-px w-4" style={{ backgroundColor: f.color }} />
        </div>
        {CORNERS.map((pos) => (
          <span key={pos} aria-hidden="true" className={cn("pointer-events-none absolute size-1.5 rotate-45", pos)} style={{ background: BRASS }} />
        ))}
      </div>
    </div>
  );
}

/** Card back (always decorative): the wolf in the window. */
export function CardBack({ size = "lg", className }: { size?: CardSize; className?: string }) {
  return (
    <div
      aria-hidden="true"
      className={cn("relative aspect-[5/7] rounded-[11px] p-[3px]", SHADOW, CARD_WIDTH[size], className)}
      style={{ background: BRASS }}
    >
      <div className="flex h-full flex-col items-center justify-center gap-2 rounded-[8px] bg-lf-paper" style={PAPER}>
        <div className="flex h-[72%] w-[72%] items-center justify-center rounded-t-full rounded-b-md p-[2px]" style={{ background: BRASS }}>
          <div
            className="flex size-full items-center justify-center overflow-hidden rounded-t-full rounded-b-[4px]"
            style={{
              backgroundImage: STARS,
              backgroundSize: "10px 10px",
              backgroundColor: "var(--lf-felt)",
              boxShadow: "inset 0 0 12px rgba(0,0,0,.35)",
            }}
          >
            {/* Wrapper carries drop-shadow: the mask on the span would clip a shadow set on it. */}
            <div className="w-[70%] drop-shadow-[0_2px_3px_rgba(0,0,0,.45)]">
              <span aria-hidden="true" className="block aspect-[42/40] w-full bg-lf-on-felt" style={maskStyle(WOLF)} />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
