import { useState, type FormEvent } from "react";
import { Link, Navigate, useNavigate } from "react-router";
import { toast } from "sonner";
import { api, ApiError } from "@/api/client";
import { PasswordInput, PasswordRules } from "@/components/AuthFields";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardFooter, CardHeader } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Ornament } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { useSession } from "@/session";

export function Signup() {
  const { session, refresh } = useSession();
  const { t } = useI18n();
  const navigate = useNavigate();
  const [username, setUsername] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [repeat, setRepeat] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  if (session) return <Navigate to="/" replace />;

  const mismatch = repeat !== "" && repeat !== password;

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (password !== repeat) return;
    setSubmitting(true);
    setError(null);
    setFieldErrors({});
    try {
      await api.post("/signup", { username, email, password });
      await refresh();
      toast.success(t("auth.signup.welcome", { name: username }));
      navigate("/");
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
        setFieldErrors(err.errors ?? {});
      } else {
        setError(t("auth.networkError"));
      }
      setSubmitting(false);
    }
  }

  return (
    <Card className="mx-auto mt-6 min-h-[34rem] w-full max-w-md md:mt-12">
      <CardHeader className="text-center">
        <h1 className="font-lf-title text-3xl font-bold">Lupus in Fabula</h1>
        <Ornament className="mx-auto max-w-xs" />
        <h2 className="font-lf-heading text-xl font-semibold">{t("auth.signup.title")}</h2>
      </CardHeader>
      <form onSubmit={onSubmit} className="flex flex-1 flex-col">
        <CardContent className="flex flex-1 flex-col gap-4">
          <div className="space-y-2">
            <Label htmlFor="username">{t("auth.signup.username")}</Label>
            <Input
              id="username"
              name="username"
              autoComplete="username"
              required
              aria-describedby="username-hint"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
            />
            <p id="username-hint" className="text-sm text-lf-ink2">
              {t("auth.signup.usernameHint")}
            </p>
            {fieldErrors.username && <p className="text-sm text-destructive">{fieldErrors.username}</p>}
          </div>
          <div className="space-y-2">
            <Label htmlFor="email">{t("auth.signup.email")}</Label>
            <Input
              id="email"
              name="email"
              type="email"
              autoComplete="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            {fieldErrors.email && <p className="text-sm text-destructive">{fieldErrors.email}</p>}
          </div>
          <div className="space-y-2">
            <Label htmlFor="password">{t("auth.signup.password")}</Label>
            <PasswordInput
              id="password"
              name="password"
              autoComplete="new-password"
              required
              aria-describedby="password-rules"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <PasswordRules id="password-rules" value={password} />
            {fieldErrors.password && <p className="text-sm text-destructive">{fieldErrors.password}</p>}
          </div>
          <div className="space-y-2">
            <Label htmlFor="repeat">{t("auth.signup.repeat")}</Label>
            <PasswordInput
              id="repeat"
              name="repeat"
              autoComplete="new-password"
              required
              aria-invalid={mismatch || undefined}
              value={repeat}
              onChange={(e) => setRepeat(e.target.value)}
            />
            {mismatch && <p className="text-sm text-destructive">{t("auth.signup.mismatch")}</p>}
          </div>
          {error && (
            <Alert variant="destructive">
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}
          <Button type="submit" className="mt-auto w-full" disabled={submitting}>
            {t("auth.signup.submit")}
          </Button>
        </CardContent>
      </form>
      <CardFooter className="justify-center gap-1 text-sm">
        <span className="text-lf-ink2">{t("auth.signup.haveAccount")}</span>
        <Link to="/login" className="underline underline-offset-4">{t("auth.signup.loginLink")}</Link>
      </CardFooter>
    </Card>
  );
}
