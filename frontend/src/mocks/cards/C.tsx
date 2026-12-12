import { factionOf } from "@/components/lupus/Faction";
import { RoleIcon } from "@/components/lupus/RoleIcon";
import { cn } from "@/lib/utils";
import { CARD_WIDTH, type Sample, type Size } from "./data";
import { BackLogo } from "./Logo";

// Variant C "Heraldic": faction-coloured card with vignette, shield, wax seal.
const SHADOW = "shadow-[0_2px_6px_rgba(0,0,0,.35)]";
const VIGNETTE = "radial-gradient(ellipse at center, rgba(255,255,255,.18) 0%, transparent 55%, rgba(0,0,0,.45) 100%)";
const SHIELD = "polygon(0 0,100% 0,100% 60%,50% 100%,0 60%)";
const ICON: Record<Size, string> = { lg: "text-2xl", md: "text-lg", sm: "text-[10px]" };

export function Face({ sample, size, className }: { sample: Sample; size: Size; className?: string }) {
  const f = factionOf(sample.type);
  return (
    <div
      role="img"
      aria-label={sample.name}
      className={cn(
        "relative flex aspect-[5/7] flex-col items-center gap-1 rounded-[10px] border-2 border-lf-brass p-2",
        SHADOW,
        size === "sm" && "p-1",
        CARD_WIDTH[size],
        className,
      )}
      style={{ backgroundImage: VIGNETTE, backgroundColor: f.color }}
    >
      {size !== "sm" && (
        <span
          className={cn("text-center font-lf-title leading-tight", size === "lg" ? "text-[11px]" : "text-[9px]")}
          style={{ color: f.ink }}
        >
          {sample.name}
        </span>
      )}
      <div
        className={cn("relative my-auto flex aspect-[5/6] w-[52%] items-center justify-center bg-lf-brass", size === "sm" && "w-[70%]")}
        style={{ clipPath: SHIELD }}
      >
        <div className="absolute inset-[2px] bg-lf-paper" style={{ clipPath: SHIELD }} />
        <span className="relative" style={{ color: f.color }}>
          <RoleIcon role={sample.role} className={ICON[size]} />
        </span>
      </div>
      {size === "lg" && (
        <p className="line-clamp-4 px-1 text-center font-lf-body text-[11px] leading-snug" style={{ color: f.ink }}>
          {sample.description}
        </p>
      )}
      {size !== "sm" && (
        <span
          className={cn(
            "flex items-center justify-center rounded-full bg-lf-wax text-lf-wax-text shadow-[0_0_0_2px_var(--lf-brass),0_1px_3px_rgba(0,0,0,.4)]",
            size === "lg" ? "size-7 text-xs" : "size-5 text-[10px]",
          )}
        >
          <i className={cn("fas", f.icon)} aria-hidden="true" />
        </span>
      )}
    </div>
  );
}

export function Back({ size, className }: { size: Size; className?: string }) {
  return (
    <div
      role="img"
      aria-label="Card back"
      className={cn("relative flex aspect-[5/7] items-center justify-center rounded-[10px] border-2 border-lf-brass", SHADOW, CARD_WIDTH[size], className)}
      style={{ backgroundImage: VIGNETTE, backgroundColor: "var(--lf-wax)" }}
    >
      <div className="relative flex aspect-[5/6] w-[60%] items-center justify-center bg-lf-brass" style={{ clipPath: SHIELD }}>
        <div className="absolute inset-[2px] bg-lf-paper" style={{ clipPath: SHIELD }} />
        <div className="relative w-[80%]">
          <BackLogo size={size} tone="brass" />
        </div>
      </div>
    </div>
  );
}
