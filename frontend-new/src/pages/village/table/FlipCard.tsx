import type { RoleName } from "@/api/types";
import { CardBack, RoleCard } from "@/components/lupus";
import { cn } from "@/lib/utils";

/** Role card that turns from its back (face down) to the role face. Decorative: the seat carries the label. */
export function FlipCard({ role, up, delay = 0, className }: { role: RoleName; up: boolean; delay?: number; className?: string }) {
  return (
    <span className={cn("tbl-flip", up && "tbl-flip-up", className)} aria-hidden="true">
      <span className="tbl-flip-inner" style={{ transitionDelay: `${delay}ms` }}>
        <span className="tbl-face">
          <CardBack size="sm" className="size-full" />
        </span>
        <span className="tbl-face tbl-face-role">
          <RoleCard role={role} size="sm" decorative className="size-full" />
        </span>
      </span>
    </span>
  );
}
