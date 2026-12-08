import { useEffect, useRef } from "react";
import { useI18n } from "@/i18n";
import { cn } from "@/lib/utils";

/** The scene pages read their dark mode from data-bs-theme on their own <html> and <body>. */
function syncSceneTheme(doc: Document) {
  const theme = document.documentElement.classList.contains("dark") ? "dark" : "light";
  doc.documentElement.dataset.bsTheme = theme;
  if (doc.body) doc.body.dataset.bsTheme = theme;
}

/** Decorative full-screen scene (a standalone HTML file in public/) behind the page content. */
export function BackgroundScene({ src, className }: { src: string; className?: string }) {
  const { t } = useI18n();
  const ref = useRef<HTMLIFrameElement>(null);

  useEffect(() => {
    const iframe = ref.current;
    if (!iframe) return;
    const sync = () => {
      if (iframe.contentDocument) syncSceneTheme(iframe.contentDocument);
    };
    // The app's dark class lives on <html>: follow it whenever it changes.
    const observer = new MutationObserver(sync);
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ["class"] });
    iframe.addEventListener("load", sync);
    return () => {
      observer.disconnect();
      iframe.removeEventListener("load", sync);
    };
  }, [src]);

  return (
    <iframe
      ref={ref}
      src={src}
      title={t("auth.background.title")}
      aria-hidden="true"
      tabIndex={-1}
      className={cn("pointer-events-none fixed inset-0 -z-10 size-full border-0", className)}
    />
  );
}
