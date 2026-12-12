import { useState, type FormEvent } from "react";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { plural, useI18n } from "@/i18n";
import {  } from "./helpers";

const NAME_MAX = 30;

type Props = {
  open: boolean;
  total: number;
  onOpenChange: (open: boolean) => void;
  /** Resolves true when the preset is saved; the dialog closes only then. */
  onSave: (name: string) => Promise<boolean>;
};

export function SavePresetDialog({ open, total, onOpenChange, onSave }: Props) {
  const { t } = useI18n();
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const trimmed = name.trim();

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!trimmed) return;
    setBusy(true);
    const saved = await onSave(trimmed);
    setBusy(false);
    if (saved) {
      setName("");
      onOpenChange(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="lf-paper max-w-[min(22rem,calc(100%-2rem))] gap-4 p-5">
        <DialogHeader>
          <DialogTitle className="font-lf-title text-lg text-lf-rubric">{t("newGame.presets.save")}</DialogTitle>
          <DialogDescription>{t("newGame.presets.saveHint", { cards: plural(t, "newGame.card", total) })}</DialogDescription>
        </DialogHeader>
        <form className="flex flex-col gap-3" onSubmit={submit}>
          <Label htmlFor="new-game-preset-name" className="text-[15px]">
            {t("newGame.presets.name")}
          </Label>
          <Input
            id="new-game-preset-name"
            value={name}
            maxLength={NAME_MAX}
            onChange={(e) => setName(e.target.value)}
            className="h-11 border-2 border-lf-brass bg-lf-paper text-base"
          />
          <div className="flex gap-2">
            <Button type="button" variant="outline" className="h-11 flex-1" onClick={() => onOpenChange(false)}>
              {t("newGame.cancel")}
            </Button>
            <Button type="submit" className="h-11 flex-1" disabled={!trimmed || busy}>
              {t("newGame.presets.submit")}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
