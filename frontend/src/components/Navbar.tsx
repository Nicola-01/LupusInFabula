import { useState } from "react";
import { Link, NavLink, useNavigate } from "react-router";
import { Languages, LogIn, LogOut, Menu, MonitorSmartphone, Moon, Sun, SunMoon, UserRound, type LucideIcon } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/api/client";
import { UserToken } from "@/components/lupus";
import { useI18n, type Lang, type MessageKey } from "@/i18n";
import { Button } from "@/components/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuRadioGroup,
  DropdownMenuRadioItem,
  DropdownMenuSeparator,
  DropdownMenuSub,
  DropdownMenuSubContent,
  DropdownMenuSubTrigger,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu";
import { Separator } from "@/components/ui/separator";
import { Sheet, SheetContent, SheetDescription, SheetTitle, SheetTrigger } from "@/components/ui/sheet";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { cn } from "@/lib/utils";
import { getThemeMode, setThemeMode, type ThemeMode } from "@/lib/theme";
import { useSession } from "@/session";

// Variant F navbar: wolf mark + title, links with a brass underline, theme and user menus.
// Below md the links, theme and account move into a Sheet (hamburger). Touch targets are 44px (min-h-11 / size-11).

const THEME_MODES: { id: ThemeMode; key: MessageKey; Icon: LucideIcon }[] = [
  { id: "light", key: "shell.theme.light", Icon: Sun },
  { id: "dark", key: "shell.theme.dark", Icon: Moon },
  { id: "auto", key: "shell.theme.auto", Icon: MonitorSmartphone },
  { id: "dynamic", key: "shell.theme.dynamic", Icon: SunMoon },
];

const LANGS: { id: Lang; key: MessageKey }[] = [
  { id: "en", key: "lang.en" },
  { id: "it", key: "lang.it" },
];

const NAV_LINK =
  "!no-underline !text-lf-navtext relative py-2 font-lf-heading tracking-wide after:absolute after:inset-x-0 after:-bottom-0.5 after:h-0.5 after:bg-lf-nav-brass after:content-[''] after:scale-x-0 motion-safe:after:transition-transform hover:after:scale-x-100";
const navLinkClass = ({ isActive }: { isActive: boolean }) => cn(NAV_LINK, isActive && "after:scale-x-100");
const ICON_BTN = "size-11 md:size-9 !text-lf-navtext hover:!bg-white/10 hover:!text-lf-navtext";
const PANEL = "lf-paper !text-lf-ink !rounded-sm";
const ITEM = "!no-underline !text-lf-ink focus:!bg-lf-hl focus:!text-lf-ink min-h-11 cursor-pointer";
const MASK = "url(/media/logo_wolf_sm.svg) center/contain no-repeat";

/** The wolf logo: a brass mask over the SVG, so it takes the nav colour. */
function WolfMark({ className }: { className?: string }) {
  return (
    <span
      aria-hidden="true"
      className={cn("inline-block size-6 shrink-0 bg-lf-nav-brass align-middle", className)}
      style={{ WebkitMask: MASK, mask: MASK }}
    />
  );
}

function ThemeMenu({ mode, onChoose }: { mode: ThemeMode; onChoose: (m: ThemeMode) => void }) {
  const { t } = useI18n();
  const current = THEME_MODES.find((m) => m.id === mode) ?? THEME_MODES[3];
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" className={ICON_BTN} aria-label={`${t("shell.theme.label")}: ${t(current.key)}`}>
          <current.Icon aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className={cn(PANEL, "min-w-44 p-1")}>
        <DropdownMenuRadioGroup value={mode} onValueChange={(v) => onChoose(v as ThemeMode)}>
          {THEME_MODES.map(({ id, key, Icon }) => (
            <DropdownMenuRadioItem key={id} value={id} className={cn(ITEM, "gap-3")}>
              <Icon aria-hidden="true" />
              {t(key)}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

function LangMenu() {
  const { lang, setLang, t } = useI18n();
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" size="icon" className={ICON_BTN} aria-label={t("lang.label")}>
          <Languages aria-hidden="true" />
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className={cn(PANEL, "min-w-44 p-1")}>
        <DropdownMenuRadioGroup value={lang} onValueChange={(v) => setLang(v as Lang)}>
          {LANGS.map(({ id, key }) => (
            <DropdownMenuRadioItem key={id} value={id} className={ITEM}>
              {t(key)}
            </DropdownMenuRadioItem>
          ))}
        </DropdownMenuRadioGroup>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

function UserMenu({ username, color, onLogout, mode, onChoose }: { username: string; color: string | null; onLogout: () => void; mode: ThemeMode; onChoose: (m: ThemeMode) => void }) {
  const navigate = useNavigate();
  const { t, lang, setLang } = useI18n();
  const current = THEME_MODES.find((m) => m.id === mode) ?? THEME_MODES[3];
  return (
    <DropdownMenu>
      <DropdownMenuTrigger asChild>
        <Button variant="ghost" aria-label={t("shell.nav.userMenu")} className="h-11 gap-2 px-2 !text-lf-navtext hover:!bg-white/10 md:h-9">
          <UserToken username={username} color={color} size="sm" />
          <span className="hidden md:inline">{username}</span>
        </Button>
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className={cn(PANEL, "min-w-44 p-1")}>
        <DropdownMenuLabel className="px-2 py-1.5 font-lf-title text-sm text-lf-rubric">{username}</DropdownMenuLabel>
        <DropdownMenuSeparator />
        <DropdownMenuItem className={ITEM} onSelect={() => navigate("/habitant/me")}>
          <UserRound aria-hidden="true" />
          {t("shell.nav.myArea")}
        </DropdownMenuItem>
        <DropdownMenuSub>
          <DropdownMenuSubTrigger className={cn(ITEM, "gap-2")}>
            <Languages aria-hidden="true" />
            {t("lang.label")}
          </DropdownMenuSubTrigger>
          <DropdownMenuSubContent className={cn(PANEL, "min-w-40 p-1")}>
            <DropdownMenuRadioGroup value={lang} onValueChange={(v) => setLang(v as Lang)}>
              {LANGS.map(({ id, key }) => (
                <DropdownMenuRadioItem key={id} value={id} className={ITEM}>
                  {t(key)}
                </DropdownMenuRadioItem>
              ))}
            </DropdownMenuRadioGroup>
          </DropdownMenuSubContent>
        </DropdownMenuSub>
        <DropdownMenuSub>
          <DropdownMenuSubTrigger className={cn(ITEM, "gap-2")}>
            <current.Icon aria-hidden="true" />
            {t("shell.theme.label")}
          </DropdownMenuSubTrigger>
          <DropdownMenuSubContent className={cn(PANEL, "min-w-40 p-1")}>
            <DropdownMenuRadioGroup value={mode} onValueChange={(v) => onChoose(v as ThemeMode)}>
              {THEME_MODES.map(({ id, key, Icon }) => (
                <DropdownMenuRadioItem key={id} value={id} className={cn(ITEM, "gap-3")}>
                  <Icon aria-hidden="true" />
                  {t(key)}
                </DropdownMenuRadioItem>
              ))}
            </DropdownMenuRadioGroup>
          </DropdownMenuSubContent>
        </DropdownMenuSub>
        <DropdownMenuSeparator />
        <DropdownMenuItem className={ITEM} onSelect={onLogout}>
          <LogOut aria-hidden="true" />
          {t("shell.nav.logout")}
        </DropdownMenuItem>
        <DropdownMenuSeparator />
        <p className="px-2 py-1 text-xs text-lf-ink2">{t("shell.nav.version", { version: __APP_VERSION__ })}</p>
      </DropdownMenuContent>
    </DropdownMenu>
  );
}

function AuthButtons() {
  const { t } = useI18n();
  return (
    <div className="hidden items-center gap-2 md:flex">
      <Button variant="secondary" size="lg" asChild className="min-h-11">
        <Link to="/login">{t("shell.nav.login")}</Link>
      </Button>
      <Button size="lg" asChild className="min-h-11">
        <Link to="/signup">{t("shell.nav.signup")}</Link>
      </Button>
    </div>
  );
}

export function Navbar() {
  const { session, refresh } = useSession();
  const { lang, setLang, t } = useI18n();
  const navigate = useNavigate();
  const [mode, setMode] = useState<ThemeMode>(getThemeMode);
  const [open, setOpen] = useState(false);
  const username = session?.user.username ?? null;
  const color = session?.user.color ?? null;
  const links = [
    { to: "/rules", label: t("shell.nav.rules") },
    { to: "/village/new", label: t("shell.nav.newVillage") },
    ...(session?.currentGame ? [{ to: `/village/${session.currentGame}`, label: t("shell.nav.yourVillage") }] : []),
  ];

  function choose(next: ThemeMode) {
    setThemeMode(next);
    setMode(next);
  }

  async function logout() {
    try {
      await api.post("/logout");
      setOpen(false);
      await refresh();
      navigate("/login");
    } catch {
      toast.error(t("shell.logout.failed"), { description: t("shell.logout.retry") });
    }
  }

  return (
    <header className="lf-nav sticky top-0 z-40 border-b-2 border-lf-nav-brass">
      <div className="mx-auto flex max-w-6xl items-center gap-2 px-3 py-2 md:gap-6 md:px-4">
        <Link
          to="/"
          className="inline-flex min-h-11 items-center gap-2 font-lf-title text-[15px] whitespace-nowrap !text-lf-navtext !no-underline sm:text-lg md:text-xl"
        >
          <WolfMark className="size-6 sm:size-7" />
          Lupus in Fabula
        </Link>

        <nav aria-label={t("shell.nav.main")} className="hidden items-center gap-6 md:flex">
          {links.map((l) => (
            <NavLink key={l.to} to={l.to} className={navLinkClass}>
              {l.label}
            </NavLink>
          ))}
        </nav>

        <div className="ml-auto flex items-center gap-1">
          {!username && <LangMenu />}
          {!username && <ThemeMenu mode={mode} onChoose={choose} />}
          {username && <UserMenu username={username} color={color} onLogout={logout} mode={mode} onChoose={choose} />}
          {session === null && <AuthButtons />}

          <Sheet open={open} onOpenChange={setOpen}>
            <SheetTrigger asChild>
              <Button variant="ghost" size="icon" className={cn(ICON_BTN, "md:hidden")} aria-label={t("shell.nav.open")}>
                <Menu aria-hidden="true" />
              </Button>
            </SheetTrigger>
            <SheetContent side="right" className={cn(PANEL, "w-72 gap-0 !rounded-none !border-y-0 !border-r-0 !border-l-[3px] p-0")}>
              <SheetTitle className="flex items-center gap-2 border-b-2 border-lf-brass p-4 font-lf-title text-lg text-lf-rubric">
                <WolfMark className="bg-lf-rubric" />
                Lupus in Fabula
              </SheetTitle>
              <SheetDescription className="sr-only">{t("shell.nav.sheetDescription")}</SheetDescription>

              <nav aria-label={t("shell.nav.mobile")} className="flex flex-col gap-1 p-4 text-lg">
                {links.map((l) => (
                  <NavLink
                    key={l.to}
                    to={l.to}
                    onClick={() => setOpen(false)}
                    className={({ isActive }) => cn(ITEM, "rounded-sm px-2", isActive && "bg-lf-hl font-bold")}
                  >
                    {l.label}
                  </NavLink>
                ))}
              </nav>

              <div className="flex flex-col gap-2 p-4">
                <p className="font-lf-heading text-xs tracking-widest text-lf-rubric">{t("shell.theme.label")}</p>
                <ToggleGroup type="single" variant="outline" value={mode} aria-label={t("shell.theme.label")} className="w-full"
                  onValueChange={(v) => v && choose(v as ThemeMode)}>
                  {THEME_MODES.map(({ id, key, Icon }) => (
                    <ToggleGroupItem key={id} value={id} aria-label={t(key)} className="min-h-11 flex-1 flex-col gap-0.5 text-xs">
                      <Icon aria-hidden="true" className="size-5" />
                      {t(key)}
                    </ToggleGroupItem>
                  ))}
                </ToggleGroup>
              </div>

              <div className="flex flex-col gap-2 p-4">
                <p className="font-lf-heading text-xs tracking-widest text-lf-rubric">{t("lang.label")}</p>
                <ToggleGroup type="single" variant="outline" value={lang} aria-label={t("lang.label")} className="w-full"
                  onValueChange={(v) => v && setLang(v as Lang)}>
                  {LANGS.map(({ id, key }) => (
                    <ToggleGroupItem key={id} value={id} className="min-h-11 flex-1 text-sm">
                      {t(key)}
                    </ToggleGroupItem>
                  ))}
                </ToggleGroup>
              </div>

              {session !== undefined && <Separator />}
              {session !== undefined && (
                <SheetAccount username={username} color={color} onLogout={logout} onDone={() => setOpen(false)} />
              )}
              <p className="mt-auto p-4 text-xs text-lf-ink2">{t("shell.nav.version", { version: __APP_VERSION__ })}</p>
            </SheetContent>
          </Sheet>
        </div>
      </div>
    </header>
  );
}

/** Account actions in the Sheet: profile and log out, or log in and sign up. */
function SheetAccount({ username, color, onLogout, onDone }: { username: string | null; color: string | null; onLogout: () => void; onDone: () => void }) {
  const { t } = useI18n();
  if (!username)
    return (
      <div className="flex flex-col gap-2 p-4">
        <Button asChild variant="outline" size="lg" className="min-h-11 w-full">
          <Link to="/login" onClick={onDone}>
            <LogIn aria-hidden="true" />
            {t("shell.nav.login")}
          </Link>
        </Button>
        <Button asChild size="lg" className="min-h-11 w-full">
          <Link to="/signup" onClick={onDone}>{t("shell.nav.signup")}</Link>
        </Button>
      </div>
    );
  return (
    <div className="flex flex-col gap-2 p-4">
      <p className="flex items-center gap-2 font-lf-title text-base text-lf-rubric">
        <UserToken username={username} color={color} size="sm" />
        {username}
      </p>
      <Button asChild variant="outline" size="lg" className="min-h-11 w-full">
        <Link to="/habitant/me" onClick={onDone}>
          <UserRound aria-hidden="true" />
          {t("shell.nav.myArea")}
        </Link>
      </Button>
      <Button variant="outline" size="lg" className="min-h-11 w-full" onClick={onLogout}>
        <LogOut aria-hidden="true" />
        {t("shell.nav.logout")}
      </Button>
    </div>
  );
}
