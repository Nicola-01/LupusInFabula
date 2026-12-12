import { factionOf } from "@/components/lupus/Faction";
import { RoleIcon } from "@/components/lupus/RoleIcon";
import { cn } from "@/lib/utils";
import { CARD_WIDTH, type Sample, type Size } from "./data";
import { BackLogo } from "./Logo";

// Variant A "Parchment": paper, double brass frame, round faction medallion.
const STRIPE = {
  backgroundImage: "repeating-linear-gradient(45deg, var(--lf-page-stripe) 0 1px, transparent 1px 8px)",
};
const FRAME = "pointer-events-none absolute inset-[3px] rounded-[6px] border border-lf-brass";
const ICON: Record<Size, string> = { lg: "text-3xl", md: "text-xl", sm: "text-base" };

export function Face({ sample, size, className }: { sample: Sample; size: Size; className?: string }) {
  const f = factionOf(sample.type);
  return (
    <div
      role="img"
      aria-label={sample.name}
      className={cn(
        "relative flex aspect-[5/7] flex-col items-center gap-2 rounded-[10px] border-2 border-lf-brass bg-lf-paper p-2 text-lf-ink shadow-[0_2px_6px_rgba(0,0,0,.35)]",
        size === "sm" && "p-1",
        CARD_WIDTH[size],
        className,
      )}
      style={STRIPE}
    >
      <span aria-hidden="true" className={FRAME} />
      {size !== "sm" && (
        <span className="font-lf-heading text-center font-bold leading-tight" style={{ fontSize: size === "lg" ? 14 : 12 }}>
          {sample.name}
        </span>
      )}
      <div
        className={cn(
          "my-auto flex aspect-square w-[55%] items-center justify-center rounded-full border-[3px] border-lf-brass",
          size === "sm" && "w-[85%] border-0",
        )}
        style={{ backgroundColor: f.color, color: f.ink }}
      >
        <RoleIcon role={sample.role} className={ICON[size]} />
      </div>
      {size === "lg" && (
        <>
          <div className="flex w-full items-center gap-1">
            <span className="h-px flex-1 bg-lf-brass" />
            <span className="size-1.5 rotate-45 bg-lf-brass" />
            <span className="h-px flex-1 bg-lf-brass" />
          </div>
          <p className="line-clamp-5 text-center font-lf-body text-[11px] leading-snug text-lf-ink2">
            {sample.description}
          </p>
        </>
      )}
      {size !== "sm" && (
        <div className="flex items-center gap-1 text-[10px] font-bold" style={{ color: f.color }}>
          <i className={cn("fas", f.icon)} aria-hidden="true" />
          {f.label}
        </div>
      )}
    </div>
  );
}

export function Back({ size, className }: { size: Size; className?: string }) {
  return (
    <div
      role="img"
      aria-label="Card back"
      className={cn(
        "relative flex aspect-[5/7] flex-col items-center justify-center gap-2 rounded-[10px] border-2 border-lf-brass bg-lf-paper shadow-[0_2px_6px_rgba(0,0,0,.35)]",
        CARD_WIDTH[size],
        className,
      )}
      style={STRIPE}
    >
      <span aria-hidden="true" className={FRAME} />
      <div className="flex aspect-square w-[62%] items-center justify-center rounded-full border-[3px] border-lf-brass">
        <BackLogo size={size} tone="wolf" />
      </div>
    </div>
  );
}
