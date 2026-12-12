import type { ReactNode } from "react";
import { CalendarDays, Mail } from "lucide-react";
import { Panel, UserToken } from "@/components/lupus";
import { formatDay, useI18n } from "@/i18n";

/** Profile card: token (or the `token` slot, e.g. the colour picker), username, registration date and (own profile only) e-mail. */
export function ProfileHeader({
  username,
  registeredOn,
  email,
  color,
  token,
  children,
}: {
  username: string;
  registeredOn: string;
  email?: string;
  color?: string | null;
  token?: ReactNode;
  children?: ReactNode;
}) {
  const { t, lang } = useI18n();
  return (
    <Panel className="flex flex-col items-center gap-5 p-6 text-center sm:flex-row sm:text-left">
      {token ?? <UserToken username={username} size="lg" color={color} />}
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <h1 className="font-lf-title text-3xl break-all sm:text-4xl">{username}</h1>
        <p className="flex items-center justify-center gap-2 text-sm text-lf-ink2 sm:justify-start">
          <CalendarDays className="size-4 shrink-0 text-lf-brass" aria-hidden="true" />
          {t("habitant.profile.villagerSince", { date: formatDay(registeredOn, lang) })}
        </p>
        {email && (
          <p className="flex items-center justify-center gap-2 text-sm text-lf-ink2 sm:justify-start">
            <Mail className="size-4 shrink-0 text-lf-brass" aria-hidden="true" />
            {email}
          </p>
        )}
      </div>
      {children}
    </Panel>
  );
}
