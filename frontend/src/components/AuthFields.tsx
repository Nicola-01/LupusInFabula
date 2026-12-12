import { useState, type ComponentProps } from "react";
import { Check, Circle, Eye, EyeOff } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useI18n } from "@/i18n";
import { usePasswordRules } from "@/lib/passwordRules";
import { cn } from "@/lib/utils";

/** Password input with a show/hide toggle. */
export function PasswordInput({ className, ...props }: ComponentProps<"input">) {
  const { t } = useI18n();
  const [shown, setShown] = useState(false);
  return (
    <div className="relative">
      <Input {...props} type={shown ? "text" : "password"} className={cn("pr-10", className)} />
      <Button
        type="button"
        variant="ghost"
        size="icon-sm"
        className="absolute top-1/2 right-1 -translate-y-1/2"
        aria-label={shown ? t("auth.password.hide") : t("auth.password.show")}
        onClick={() => setShown((s) => !s)}
      >
        {shown ? <EyeOff /> : <Eye />}
      </Button>
    </div>
  );
}

/** Live checklist of the password rules (a hint on the input format, not a game rule). */
export function PasswordRules({ value, id }: { value: string; id: string }) {
  const { t } = useI18n();
  const rules = usePasswordRules();
  return (
    <ul id={id} aria-label={t("auth.rules.label")} className="grid grid-cols-2 gap-x-2 gap-y-0.5 text-xs">
      {rules.map((rule) => {
        const ok = rule.test(value);
        return (
          <li
            key={rule.label}
            className={cn("flex items-center gap-1", ok ? "font-bold text-lf-seal-ok" : "text-lf-ink2")}
          >
            {ok ? <Check className="size-3.5 shrink-0" aria-hidden="true" /> : <Circle className="size-3.5 shrink-0" aria-hidden="true" />}
            <span>
              {rule.label}
              {ok && <span className="sr-only"> {t("auth.rules.met")}</span>}
            </span>
          </li>
        );
      })}
    </ul>
  );
}
