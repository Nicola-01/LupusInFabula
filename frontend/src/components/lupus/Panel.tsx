import type { ComponentProps } from "react";
import { cn } from "@/lib/utils";

/** Gilded double-border parchment: the base of every content container and popup. */
export function Panel({ className, ...props }: ComponentProps<"div">) {
  return <div className={cn("lf-paper relative p-6", className)} {...props} />;
}
