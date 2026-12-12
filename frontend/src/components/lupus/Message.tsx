import type { LucideIcon } from "lucide-react";
import { CircleAlert, CircleCheck, Info, TriangleAlert } from "lucide-react";
import { cn } from "@/lib/utils";

export type MessageKind = "error" | "info" | "warning" | "success";

/** role: live-region role; seal: classes of the seal disc; label: screen-reader text. */
export const MESSAGE_KINDS: Record<MessageKind, { Icon: LucideIcon; seal: string; role: "alert" | "status"; label: string }> = {
  error: { Icon: CircleAlert, seal: "bg-lf-wax text-lf-wax-text", role: "alert", label: "Error" },
  info: { Icon: Info, seal: "bg-lf-seal-info text-lf-seal-info-text", role: "status", label: "Info" },
  warning: { Icon: TriangleAlert, seal: "bg-lf-seal-warn text-lf-seal-warn-text", role: "alert", label: "Warning" },
  success: { Icon: CircleCheck, seal: "bg-lf-seal-ok text-lf-seal-ok-text", role: "status", label: "Success" },
};

/** Wax-style seal icon, used by the toasts. */
export function MessageSeal({ kind = "info", small = false }: { kind?: MessageKind; small?: boolean }) {
  const { Icon, seal, label } = MESSAGE_KINDS[kind];
  return (
    <span className={cn("lf-seal", small && "lf-seal-sm", seal)}>
      <Icon className={small ? "size-4" : "size-6"} aria-hidden="true" />
      <span className="sr-only">{label}</span>
    </span>
  );
}
