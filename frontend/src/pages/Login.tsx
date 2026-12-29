import { useState, type FormEvent } from "react";
import { Link, Navigate, useNavigate } from "react-router";
import { api } from "@/api/client";
import { PasswordInput } from "@/components/AuthFields";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardFooter, CardHeader } from "@/components/ui/card";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Ornament } from "@/components/lupus";
import { useI18n } from "@/i18n";
import { errorText } from "@/lib/errors";
import { useSession } from "@/session";

export function Login() {
  const { session, refresh } = useSession(); // refresh never rejects
  const { t } = useI18n();
  const navigate = useNavigate();
  const [user, setUser] = useState("");
  const [password, setPassword] = useState("");
  const [keepLogged, setKeepLogged] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (session) return <Navigate to="/" replace />;

  async function onSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await api.post("/login", { user, password, keepLogged });
      await refresh(); // best effort: a failed session check must not look like a failed login
      navigate("/");
    } catch (err) {
      setError(errorText(err, t));
      setSubmitting(false);
    }
  }

  return (
    <Card className="mx-auto mt-6 w-full max-w-md md:mt-12">
      <CardHeader className="text-center">
        <h1 className="font-lf-title text-3xl font-bold">Lupus in Fabula</h1>
        <Ornament className="mx-auto max-w-xs" />
        <h2 className="font-lf-heading text-xl font-semibold">{t("auth.login.title")}</h2>
      </CardHeader>
      <form onSubmit={onSubmit} className="flex flex-1 flex-col">
        <CardContent className="flex flex-1 flex-col gap-4">
          <div className="space-y-2">
            <Label htmlFor="user">{t("auth.login.user")}</Label>
            <Input
              id="user"
              name="user"
              autoComplete="username"
              required
              value={user}
              onChange={(e) => setUser(e.target.value)}
            />
          </div>
          <div className="space-y-2">
            <Label htmlFor="password">{t("auth.login.password")}</Label>
            <PasswordInput
              id="password"
              name="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>
          <div className="flex items-center gap-2">
            <Checkbox
              id="keepLogged"
              checked={keepLogged}
              onCheckedChange={(v) => setKeepLogged(v === true)}
            />
            <Label htmlFor="keepLogged">{t("auth.login.keepLogged")}</Label>
          </div>
          {error && (
            <Alert variant="destructive">
              <AlertDescription>{error}</AlertDescription>
            </Alert>
          )}
          <Button type="submit" className="w-full" disabled={submitting}>
            {t("auth.login.submit")}
          </Button>
        </CardContent>
      </form>
      <CardFooter className="flex-col gap-2 text-sm">
        <span className="text-lf-ink2">{t("auth.login.noAccount")}</span>
        <Button asChild variant="outline" className="w-full">
          <Link to="/signup">{t("auth.login.signupLink")}</Link>
        </Button>
      </CardFooter>
    </Card>
  );
}
