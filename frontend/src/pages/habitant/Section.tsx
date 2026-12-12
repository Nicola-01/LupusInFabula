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

/** Profile tabs: folder tabs on a brass line; the active one is parchment and covers the line. */
export const tabListClass = "flex h-auto w-full justify-start gap-1 overflow-x-auto rounded-none border-b-2 border-lf-brass bg-transparent p-0";
export const tabTriggerClass =
  "-mb-[2px] h-auto flex-none rounded-none rounded-t-md border-2 border-b-0 border-transparent bg-transparent px-5 pt-2 pb-2.5 font-lf-heading text-base font-semibold text-lf-ink2 shadow-none hover:text-lf-ink data-[state=active]:border-lf-brass data-[state=active]:bg-lf-paper data-[state=active]:text-lf-ink data-active:border-lf-brass data-active:bg-lf-paper data-active:text-lf-ink data-active:shadow-none dark:text-lf-ink2 dark:hover:text-lf-ink dark:data-active:border-lf-brass dark:data-active:bg-lf-paper dark:data-active:text-lf-ink";
