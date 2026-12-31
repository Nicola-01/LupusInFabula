import type { ReactNode } from "react";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Ornament, Panel } from "@/components/lupus";
import { cn } from "@/lib/utils";

/** Titled parchment block with a brass ornament under the heading. */
export function Section({ title, className, children }: { title: string; className?: string; children: ReactNode }) {
  return (
    <Panel className={cn("flex flex-col gap-4", className)}>
      <h2 className="font-lf-heading text-xl font-semibold text-lf-rubric">{title}</h2>
      <Ornament />
      {children}
    </Panel>
  );
}

export function ErrorNote({ message }: { message: string }) {
  return (
    <Alert variant="destructive">
      <AlertDescription>{message}</AlertDescription>
    </Alert>
  );
}

/** Profile tabs: one parchment strip as wide as the panels, split evenly; the active tab is tinted and underlined in brass. */
export const tabListClass =
  "lf-paper flex w-full items-stretch divide-x divide-lf-brass/40 overflow-x-auto overflow-y-hidden rounded-[2px] bg-lf-paper p-0 group-data-horizontal/tabs:h-auto";
export const tabTriggerClass =
  "h-auto min-h-12 flex-1 rounded-none after:hidden border-y-0 border-l-0 px-2 py-2 font-lf-heading text-sm font-semibold text-lf-ink2 transition-colors hover:bg-lf-hl hover:text-lf-ink focus-visible:ring-0 focus-visible:outline-2 focus-visible:-outline-offset-4 focus-visible:outline-current sm:text-base data-active:bg-lf-hl data-active:text-lf-ink group-data-[variant=default]/tabs-list:data-active:shadow-[inset_0_-3px_0_var(--lf-brass)] dark:text-lf-ink2 dark:hover:text-lf-ink dark:data-active:border-lf-brass/40 dark:data-active:bg-lf-hl dark:data-active:text-lf-ink";
