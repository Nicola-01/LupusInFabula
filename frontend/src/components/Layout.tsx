import { Outlet, useLocation } from "react-router";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { LfToaster } from "@/components/lupus";
import { BackgroundScene } from "@/components/BackgroundScene";
import { ErrorBoundary } from "@/components/ErrorBoundary";
import { Navbar } from "@/components/Navbar";
import { useI18n } from "@/i18n";
import { useSession } from "@/session";

// Background scene per page; pages sharing a scene keep the same iframe across navigation.
const SCENES: Record<string, string> = {
  "/": "/backgrounds/village.html",
  "/login": "/backgrounds/login.html",
  "/signup": "/backgrounds/login.html",
  "/rules": "/backgrounds/rules.html",
};

export function Layout() {
  const { pathname } = useLocation();
  const { error, refresh } = useSession();
  // every profile page (/habitant/me, /habitant/<name>) shares one scene
  const scene = SCENES[pathname] ?? (pathname.startsWith("/habitant/") ? "/backgrounds/habitant.html" : undefined);
  return (
    <div className="flex min-h-screen flex-col">
      {scene && <BackgroundScene src={scene} />}
      <Navbar />
      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-6">
        {error && <Unreachable onRetry={refresh} />}
        <ErrorBoundary key={pathname}>
          <Outlet />
        </ErrorBoundary>
      </main>
      <LfToaster />
    </div>
  );
}

/** Shown when GET /api/session failed for a reason other than 401: the pages would otherwise show skeletons forever. */
function Unreachable({ onRetry }: { onRetry: () => Promise<void> }) {
  const { t } = useI18n();
  return (
    <Alert variant="destructive" className="mb-4">
      <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
        <span>{t("shell.session.unreachable")}</span>
        <Button size="sm" variant="outline" onClick={onRetry}>
          {t("shell.session.retry")}
        </Button>
      </AlertDescription>
    </Alert>
  );
}
