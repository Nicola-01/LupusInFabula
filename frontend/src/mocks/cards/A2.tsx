import { factionOf } from "@/components/lupus/Faction";
import { RoleIcon } from "@/components/lupus/RoleIcon";
import { cn } from "@/lib/utils";
import { CARD_WIDTH, type Sample, type Size } from "./data";
import { BRASS, gemStyle, PAPER, tint } from "./fx";
import { BackLogo } from "./Logo";

// Variant A2 "Parchment, faction tint": A with the faction colour on the ribbon, the art glow and the footer pill.
// Fixed grid rows so the art and text rows are the same height on every card.
const ICON: Record<Size, string> = { lg: "text-3xl", md: "text-xl", sm: "text-base" };
const ROWS: Record<Size, string> = {
  lg: "grid-rows-[auto_minmax(0,9fr)_minmax(0,6fr)_auto]",
  md: "grid-rows-[auto_minmax(0,1fr)_auto]",
  sm: "grid-rows-1",
};
const GEM_WIDTH: Record<Size, string> = { lg: "w-[62%]", md: "w-[62%]", sm: "w-[85%]" };
const RIBBON_FONT: Record<Size, number> = { lg: 13, md: 11, sm: 11 };
const DIAMONDS = ["left-1/2 top-0 -translate-x-1/2", "right-0 top-1/2 -translate-y-1/2", "bottom-0 left-1/2 -translate-x-1/2", "left-0 top-1/2 -translate-y-1/2"];
const SHADOW = "shadow-[0_2px_6px_rgba(0,0,0,.35)]";

function Divider() {
  return (
    <div className="flex items-center gap-1" aria-hidden="true">
      <span className="h-px flex-1 bg-lf-brass" />
      <span className="size-1.5 rotate-45 bg-lf-brass" />
      <span className="h-px flex-1 bg-lf-brass" />
    </div>
  );
}

export function Face({ sample, size, className }: { sample: Sample; size: Size; className?: string }) {
  const f = factionOf(sample.type);
  return (
    <div
      role="img"
      aria-label={sample.name}
      className={cn("relative aspect-[5/7] rounded-[11px] p-[3px]", SHADOW, CARD_WIDTH[size], className)}
      style={{ background: BRASS }}
    >
      <div className={cn("relative grid h-full overflow-hidden rounded-[8px] bg-lf-paper text-lf-ink", ROWS[size])} style={PAPER}>
        {size !== "sm" && (
          <div className="pt-[7px]">
            <div
              className="truncate whitespace-nowrap px-5 py-0.5 text-center font-lf-heading font-bold leading-5"
              style={{
                background: `linear-gradient(180deg, color-mix(in srgb, ${f.color} 80%, white), ${f.color} 60%, color-mix(in srgb, ${f.color} 80%, black))`,
                clipPath: "polygon(0 0,100% 0,96% 50%,100% 100%,0 100%,4% 50%)",
                color: f.ink,
                textShadow: "0 1px 1px rgba(0,0,0,.35)",
                fontSize: RIBBON_FONT[size],
              }}
            >
              {sample.name}
            </div>
          </div>
        )}
        <div
          className="flex min-h-0 items-center justify-center"
          style={{
            backgroundImage: `radial-gradient(circle at 50% 50%, ${tint(f.color, 45)} 0%, ${tint(f.color, 15)} 55%, transparent 75%)`,
          }}
        >
          <div className={cn("flex aspect-square items-center justify-center rounded-full p-[3px]", GEM_WIDTH[size])} style={{ background: BRASS }}>
            <div className="flex size-full items-center justify-center rounded-full" style={{ ...gemStyle(f.color), color: f.ink }}>
              <RoleIcon role={sample.role} className={cn(ICON[size], "drop-shadow-[0_1px_1px_rgba(0,0,0,.4)]")} />
            </div>
          </div>
        </div>
        {size === "lg" && (
          <div className="flex min-h-0 flex-col gap-1 overflow-hidden px-3">
            <Divider />
            <p className="line-clamp-6 overflow-hidden font-lf-body text-[10px] leading-snug text-lf-ink2">{sample.description}</p>
          </div>
        )}
        {size !== "sm" && (
          <div className="flex justify-center pb-2 pt-1">
            <span
              className="inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-bold whitespace-nowrap"
              style={{ backgroundColor: f.color, color: f.ink }}
            >
              <i className={cn("fas", f.icon)} aria-hidden="true" />
              {f.label}
            </span>
          </div>
        )}
        {size !== "sm" && (
          <span aria-hidden="true" className="pointer-events-none absolute inset-1 rounded-[5px] border" style={{ borderColor: tint(f.color, 70) }} />
        )}
      </div>
    </div>
  );
}

export function Back({ size, className }: { size: Size; className?: string }) {
  return (
    <div
      role="img"
      aria-label="Card back"
      className={cn("relative aspect-[5/7] rounded-[11px] p-[3px]", SHADOW, CARD_WIDTH[size], className)}
      style={{ background: BRASS }}
    >
      <div className="relative flex h-full flex-col items-center justify-center gap-2 rounded-[8px] bg-lf-paper" style={PAPER}>
        {size !== "sm" && <span aria-hidden="true" className="pointer-events-none absolute inset-1 rounded-[5px] border border-lf-brass" />}
        <div className="relative flex aspect-square w-[62%] items-center justify-center">
          {size !== "sm" &&
            DIAMONDS.map((pos) => <span key={pos} aria-hidden="true" className={cn("absolute size-2 rotate-45", pos)} style={{ background: BRASS }} />)}
          <div className="flex aspect-square w-full items-center justify-center rounded-full p-[3px]" style={{ background: BRASS }}>
            <div className="flex size-full items-center justify-center rounded-full bg-lf-paper">
              <BackLogo size={size} tone="wolf" />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
