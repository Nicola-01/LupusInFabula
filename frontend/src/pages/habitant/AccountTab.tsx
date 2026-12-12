import { useState, type FormEvent } from "react";
import { useNavigate } from "react-router";
import { toast } from "sonner";
import { api, ApiError } from "@/api/client";
import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";
import { useSession } from "@/session";
import { errorText } from "@/lib/errors";
import { ErrorNote, Section } from "@/pages/habitant/Section";
import { useI18n } from "@/i18n";

export function AccountTab({ profile, onSaved }: { profile: S["ProfileResponse"]; onSaved: () => void }) {
  return (
    <div className="flex w-full flex-col gap-6">
      <EditProfileForm profile={profile} onSaved={onSaved} />
      <DeleteAccountForm />
    </div>
  );
}

function FieldError({ id, message }: { id: string; message?: string }) {
  return message ? <p id={id} className="text-sm text-lf-wax">{message}</p> : null;
}

function EditProfileForm({ profile, onSaved }: { profile: S["ProfileResponse"]; onSaved: () => void }) {
  const { t } = useI18n();
  const { refresh } = useSession();
  const [username, setUsername] = useState(profile.username);
  const [email, setEmail] = useState(profile.email ?? "");
  const [password, setPassword] = useState("");
  const [currentPassword, setCurrentPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    setFieldErrors({});
    try {
      await api.put<S["ProfileResponse"]>("/user/me", {
        currentPassword,
        ...(username !== profile.username ? { username } : {}),
        ...(email !== (profile.email ?? "") ? { email } : {}),
        ...(password ? { password } : {}),
      });
      toast.success(t("habitant.account.saved"));
      setPassword("");
      setCurrentPassword("");
      await refresh();
      onSaved();
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
        setFieldErrors(err.errors ?? {});
      } else {
        setError(errorText(err, t));
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <Section title={t("habitant.account.credentials")}>
        <form onSubmit={onSubmit} className="flex flex-col gap-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor="username">{t("habitant.account.username")}</Label>
              <Input
                id="username"
                name="username"
                autoComplete="username"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                aria-invalid={!!fieldErrors.username}
                aria-describedby={fieldErrors.username ? "username-error" : undefined}
              />
              <FieldError id="username-error" message={fieldErrors.username} />
            </div>
            <div className="space-y-2">
              <Label htmlFor="email">{t("habitant.account.email")}</Label>
              <Input
                id="email"
                name="email"
                type="email"
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                aria-invalid={!!fieldErrors.email}
                aria-describedby={fieldErrors.email ? "email-error" : undefined}
              />
              <FieldError id="email-error" message={fieldErrors.email} />
            </div>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-2">
              <Label htmlFor="new-password">{t("habitant.account.newPassword")}</Label>
              <Input
                id="new-password"
                name="password"
                type="password"
                autoComplete="new-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                aria-invalid={!!fieldErrors.password}
                aria-describedby={fieldErrors.password ? "new-password-hint password-error" : "new-password-hint"}
              />
              <p id="new-password-hint" className="text-sm text-lf-ink2">{t("habitant.account.keepPassword")}</p>
              <FieldError id="password-error" message={fieldErrors.password} />
            </div>
            <div className="space-y-2">
              <Label htmlFor="current-password">{t("habitant.account.currentPassword")}</Label>
              <Input
                id="current-password"
                name="currentPassword"
                type="password"
                autoComplete="current-password"
                required
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                aria-invalid={!!fieldErrors.currentPassword}
                aria-describedby={fieldErrors.currentPassword ? "currentPassword-error" : undefined}
              />
              <FieldError id="currentPassword-error" message={fieldErrors.currentPassword} />
            </div>
          </div>
          {error && <ErrorNote message={error} />}
          <Button type="submit" className="self-end" disabled={submitting}>{t("habitant.account.save")}</Button>
        </form>
    </Section>
  );
}

function DeleteAccountForm() {
  const { t } = useI18n();
  const { refresh } = useSession();
  const navigate = useNavigate();
  const [currentPassword, setCurrentPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onDelete() {
    setSubmitting(true);
    setError(null);
    try {
      await api.del("/user/me", { currentPassword });
      await refresh();
      navigate("/");
      toast.success(t("habitant.account.deleted"));
    } catch (err) {
      setError(errorText(err, t));
      setSubmitting(false);
    }
  }

  return (
    <div className="flex flex-col items-start gap-2 border-t border-lf-brass/40 pt-6 sm:flex-row sm:items-center sm:justify-between">
      <p className="text-sm text-lf-ink2">{t("habitant.account.deleteWarning")}</p>
      <AlertDialog>
        <AlertDialogTrigger asChild>
          <Button variant="outline" className="border-lf-wax text-lf-wax hover:bg-lf-wax/10">
            {t("habitant.account.deleteButton")}
          </Button>
        </AlertDialogTrigger>
        <AlertDialogContent className="lf-paper">
          <AlertDialogHeader>
            <AlertDialogTitle>{t("habitant.account.deleteTitle")}</AlertDialogTitle>
            <AlertDialogDescription>{t("habitant.account.deleteConfirm")}</AlertDialogDescription>
          </AlertDialogHeader>
          <div className="space-y-2">
            <Label htmlFor="delete-password">{t("habitant.account.currentPassword")}</Label>
            <Input id="delete-password" name="delete-password" type="password" autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} />
          </div>
          {error && <ErrorNote message={error} />}
          <AlertDialogFooter>
            <AlertDialogCancel>{t("common.cancel")}</AlertDialogCancel>
            <Button variant="destructive" disabled={submitting || currentPassword === ""} onClick={onDelete}>
              {t("habitant.account.deleteButton")}
            </Button>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
