import { useState } from "react";
import { toast } from "sonner";
import { Palette } from "lucide-react";
import { HexColorPicker } from "react-colorful";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Popover, PopoverContent, PopoverTrigger } from "@/components/ui/popover";
import { ToggleGroup, ToggleGroupItem } from "@/components/ui/toggle-group";
import { UserToken, userColor } from "@/components/lupus";
import { USER_COLORS } from "@/components/lupus/UserToken";
import { useSession } from "@/session";
import { errorText } from "@/lib/errors";
import { useI18n } from "@/i18n";

/** Profile token as a button that opens the colour picker; saving the colour refreshes the session and calls onSaved. */
export function ColorPopover({ profile, onSaved }: { profile: S["ProfileResponse"]; onSaved: () => void }) {
  const { t } = useI18n();
  const { refresh } = useSession();
  const defaultColor = userColor(profile.username);
  const [value, setValue] = useState(profile.color ?? defaultColor);
  const [draft, setDraft] = useState(value);
  const [busy, setBusy] = useState(false);

  async function save(color: string | null, shown: string) {
    setBusy(true);
    try {
      await api.put("/user/me/color", { color });
      setValue(shown);
      setDraft(shown);
      toast.success(t("habitant.account.colorSaved"));
      await refresh();
      onSaved();
    } catch (e) {
      toast.error(errorText(e, t));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Popover>
      <PopoverTrigger asChild>
        <button type="button" aria-label={t("habitant.account.colorPick")} className="group relative rounded-full focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-lf-focus">
          <UserToken username={profile.username} color={value} size="lg" />
          <span aria-hidden="true" className="absolute -right-1 -bottom-1 flex size-8 items-center justify-center rounded-full border-2 border-lf-brass bg-lf-paper text-lf-ink shadow group-hover:bg-lf-hl">
            <Palette className="size-4" />
          </span>
        </button>
      </PopoverTrigger>
      <PopoverContent align="start" className="lf-paper flex w-72 flex-col gap-3 p-4">
        <p className="font-lf-heading font-semibold">{t("habitant.account.colorTitle")}</p>
        <p className="text-sm text-lf-ink2">{t("habitant.account.colorHint")}</p>
        <HexColorPicker
          color={value}
          onChange={(c) => {
            setValue(c.toLowerCase());
            setDraft(c.toLowerCase());
          }}
          style={{ width: "100%" }}
        />
        <ToggleGroup
          type="single"
          value={value}
          onValueChange={(v) => {
            if (!v) return;
            setValue(v);
            setDraft(v);
          }}
          aria-label={t("habitant.account.colorPalette")}
          className="grid grid-cols-6 justify-items-center gap-2"
        >
          {USER_COLORS.map((c) => (
            <ToggleGroupItem
              key={c.hex}
              value={c.hex}
              size="sm"
              aria-label={c.name}
              title={c.name}
              style={{ backgroundColor: c.hex }}
              className="size-8 min-w-0 shrink-0 aspect-square rounded-full border-2 border-lf-brass p-0 hover:brightness-110 data-[state=on]:ring-[3px] data-[state=on]:ring-lf-ink data-[state=on]:ring-offset-2 data-[state=on]:ring-offset-lf-paper"
            />
          ))}
        </ToggleGroup>
        <div className="flex items-center gap-3">
          <Label htmlFor="user-color">{t("habitant.account.colorLabel")}</Label>
          <Input
            id="user-color"
            value={draft}
            onChange={(e) => {
              setDraft(e.target.value);
              if (/^#[0-9a-fA-F]{6}$/.test(e.target.value)) setValue(e.target.value.toLowerCase());
            }}
            aria-invalid={!/^#[0-9a-fA-F]{6}$/.test(draft)}
            maxLength={7}
            placeholder="#3d5a2a"
            className="w-32 font-mono"
          />
        </div>
        <div className="flex gap-2">
          {profile.color !== null && (
            <Button type="button" variant="outline" disabled={busy} onClick={() => save(null, defaultColor)}>
              {t("habitant.account.colorReset")}
            </Button>
          )}
          <Button type="button" className="flex-1" disabled={busy || value === (profile.color ?? defaultColor)} onClick={() => save(value, value)}>
            {t("habitant.account.colorSave")}
          </Button>
        </div>
      </PopoverContent>
    </Popover>
  );
}
