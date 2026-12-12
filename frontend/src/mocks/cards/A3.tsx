import { factionOf } from "@/components/lupus/Faction";
import { RoleIcon } from "@/components/lupus/RoleIcon";
import { cn } from "@/lib/utils";
import { CARD_WIDTH, type Sample, type Size } from "./data";
import { BRASS, maskStyle, PAPER, WOLF } from "./fx";
import { Face as AFace } from "./A";

// Variant A3 "Parchment, illuminated window": the art sits in an arched stained-glass window.
// Fixed grid rows so the art and text rows are the same height on every card.
const ICON: Record<Size, string> = { lg: "text-3xl", md: "text-xl", sm: "text-base" };
const ROWS: Record<Size, string> = {
  lg: "grid-rows-[auto_minmax(0,9fr)_minmax(0,6fr)_auto]",
  md: "grid-rows-[auto_minmax(0,1fr)_auto]",
  sm: "grid-rows-1",
};
const NAME_FONT: Record<Size, number> = { lg: 13, md: 11, sm: 11 };
const STARS = "radial-gradient(rgba(255,255,255,.35) 1px, transparent 1.5px)";
const SHADOW = "shadow-[0_2px_6px_rgba(0,0,0,.35)]";
const CORNERS = ["left-1 top-1", "right-1 top-1", "bottom-1 left-1", "bottom-1 right-1"];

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
  if (size === "sm") return <AFace sample={sample} size={size} className={className} />;
  const f = factionOf(sample.type);
  return (
    <div
      role="img"
      aria-label={sample.name}
      className={cn("relative aspect-[5/7] rounded-[11px] p-[3px]", SHADOW, CARD_WIDTH[size], className)}
      style={{ background: BRASS }}
    >
      <div className={cn("relative grid h-full overflow-hidden rounded-[8px] bg-lf-paper text-lf-ink", ROWS[size])} style={PAPER}>
        <div className="flex min-w-0 items-center justify-center gap-1.5 px-3 pt-2">
          <i className={cn("fas text-[10px]", f.icon)} aria-hidden="true" style={{ color: f.color }} />
          <span className="min-w-0 truncate font-lf-heading font-bold" style={{ fontSize: NAME_FONT[size] }}>
            {sample.name}
          </span>
          <i className={cn("fas text-[10px]", f.icon)} aria-hidden="true" style={{ color: f.color }} />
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
                  <RoleIcon role={sample.role} className={ICON[size]} />
                </div>
              </div>
            </div>
          </div>
        </div>
        {size === "lg" && (
          <div className="flex min-h-0 flex-col gap-1 overflow-hidden px-3 pt-1">
            <Divider />
            <p className="line-clamp-6 overflow-hidden font-lf-body text-[10px] leading-snug text-lf-ink2">{sample.description}</p>
          </div>
        )}
        <div
          className="flex items-center justify-center gap-1.5 whitespace-nowrap pb-2 pt-1 text-[10px] font-bold"
          style={{ color: f.color }}
        >
          <span className="h-px w-4" style={{ backgroundColor: f.color }} />
          <i className={cn("fas", f.icon)} aria-hidden="true" />
          {f.label}
          <span className="h-px w-4" style={{ backgroundColor: f.color }} />
        </div>
        {CORNERS.map((pos) => (
          <span key={pos} aria-hidden="true" className={cn("pointer-events-none absolute size-1.5 rotate-45", pos)} style={{ background: BRASS }} />
        ))}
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
