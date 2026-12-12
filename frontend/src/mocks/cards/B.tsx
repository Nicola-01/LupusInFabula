import { factionOf } from "@/components/lupus/Faction";
import { RoleIcon } from "@/components/lupus/RoleIcon";
import { cn } from "@/lib/utils";
import { CARD_WIDTH, type Sample, type Size } from "./data";
import { BackLogo } from "./Logo";
import { BRASS } from "./fx";

// Variant B "Playing card": faction-coloured card, paper panel, corner indices, brass ribbon.
const SHADOW = "shadow-[0_2px_6px_rgba(0,0,0,.35)]";
const RIBBON_CLIP = "polygon(0 0, 100% 0, 97% 50%, 100% 100%, 0 100%, 3% 50%)";
const LATTICE_LINE = "color-mix(in srgb, var(--lf-brass) 40%, transparent)";

export function Face({ sample, size, className }: { sample: Sample; size: Size; className?: string }) {
  const f = factionOf(sample.type);
  const abbr = sample.name.slice(0, 3).toUpperCase();

  if (size === "sm") {
    return (
      <div
        role="img"
        aria-label={sample.name}
        className={cn("flex aspect-[5/7] items-center justify-center rounded-[10px] border-2 border-lf-brass", SHADOW, CARD_WIDTH[size], className)}
        style={{ backgroundColor: f.color, color: f.ink }}
      >
        <RoleIcon role={sample.role} className="text-base" />
      </div>
    );
  }

  const index = (
    <div className="flex flex-col items-center leading-none" style={{ color: f.color }}>
      <RoleIcon role={sample.role} className="text-[10px]" />
      <span className="mt-0.5 font-lf-heading text-[10px] font-bold">{abbr}</span>
    </div>
  );

  return (
    <div
      role="img"
      aria-label={sample.name}
      className={cn("@container relative aspect-[5/7] rounded-[10px] border-2 border-lf-brass", SHADOW, CARD_WIDTH[size], className)}
      style={{ backgroundColor: f.color }}
    >
      <div className="absolute inset-[6px] rounded-md bg-lf-paper" />
      <div className="absolute left-[10px] top-[10px]">{index}</div>
      <div className="absolute bottom-[10px] right-[10px] rotate-180">{index}</div>
      <div className="absolute inset-x-0 top-[24%] flex justify-center" style={{ color: f.color, fontSize: "40cqw" }}>
        <RoleIcon role={sample.role} />
      </div>
      <div
        className="absolute inset-x-[4px] top-[66%] flex h-[16%] items-center justify-center bg-lf-brass font-lf-heading text-[10px] font-bold uppercase tracking-wide text-[#1f160f]"
        style={{ clipPath: RIBBON_CLIP }}
      >
        {sample.name}
      </div>
    </div>
  );
}

export function Back({ size, className }: { size: Size; className?: string }) {
  return (
    <div
      role="img"
      aria-label="Card back"
      className={cn("relative aspect-[5/7] rounded-[10px] border-2 border-lf-brass bg-lf-felt", SHADOW, CARD_WIDTH[size], className)}
      style={{
        backgroundImage: `repeating-linear-gradient(45deg, ${LATTICE_LINE} 0 1px, transparent 1px 12px), repeating-linear-gradient(-45deg, ${LATTICE_LINE} 0 1px, transparent 1px 12px)`,
      }}
    >
      <div className="absolute left-1/2 top-1/2 flex h-[60%] w-[72%] -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-[50%] p-[3px]" style={{ background: BRASS }}>
        <div className="flex size-full items-center justify-center rounded-[50%] bg-lf-felt">
          <BackLogo size={size} tone="brass" />
        </div>
      </div>
    </div>
  );
}
