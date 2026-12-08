import { useState, type Dispatch, type SetStateAction } from "react";
import type { S } from "@/api/types";
import { Checkbox } from "@/components/ui/checkbox";
import { Input } from "@/components/ui/input";
import { pickLang, useI18n } from "@/i18n";
import { useLabels } from "@/lib/labels";
import { clampMinutes, MAX_MINUTES, MIN_MINUTES, type SettingName } from "./helpers";

type Props = {
  settings: S["SettingResponse"][];
  enabled: SettingName[];
  setEnabled: Dispatch<SetStateAction<SettingName[]>>;
  timerOn: boolean;
  setTimerOn: Dispatch<SetStateAction<boolean>>;
  minutes: number;
  setMinutes: Dispatch<SetStateAction<number>>;
};

const ROW = "flex min-h-14 items-center gap-3 border-b border-dashed border-[rgba(92,70,48,.4)] py-3 text-[16px] last:border-0";
const BOX = "size-6 border-2 border-lf-brass bg-lf-paper data-[state=checked]:border-lf-felt data-[state=checked]:bg-lf-felt";

/** Optional rules from GET /game/settings, then the timer (on/off and minutes per phase). */
export function OptionsStep({ settings, enabled, setEnabled, timerOn, setTimerOn, minutes, setMinutes }: Props) {
  const { t, lang } = useI18n();
  const { settingLabel } = useLabels();
  const toggle = (name: SettingName, on: boolean) =>
    setEnabled((list) => (on ? [...list, name] : list.filter((x) => x !== name)));
  // the raw text, so the field can be empty while typing; the value is clamped on blur and in buildCreateBody
  const [text, setText] = useState(String(minutes));
  const onChange = (value: string) => {
    setText(value);
    if (value.trim() !== "" && Number.isFinite(Number(value))) setMinutes(Number(value));
  };
  const onBlur = () => {
    const clamped = clampMinutes(Number(text));
    setText(String(clamped));
    setMinutes(clamped);
  };

  return (
    <div className="flex flex-col">
      {settings.map((s) => (
        <label key={s.name} className={ROW}>
          <Checkbox className={BOX} checked={enabled.includes(s.name)} onCheckedChange={(v) => toggle(s.name, v === true)} />
          <span className="leading-snug">
            <b className="block">{settingLabel[s.name]}</b>
            <span className="text-[15px] text-lf-ink2">{pickLang(s.description, lang)}</span>
          </span>
        </label>
      ))}

      <div className="flex min-h-14 flex-wrap items-center gap-3 py-3">
        <label className="flex items-center gap-3 text-[16px]">
          <Checkbox className={BOX} checked={timerOn} onCheckedChange={(v) => setTimerOn(v === true)} />
          <span>{t("newGame.options.timer")}</span>
        </label>
        <div className="flex items-center gap-2">
          <Input
            id="new-game-timer-minutes"
            type="number"
            inputMode="numeric"
            min={MIN_MINUTES}
            max={MAX_MINUTES}
            aria-label={t("newGame.options.minutes")}
            className="h-11 w-20 border-2 border-lf-brass bg-lf-paper text-base"
            value={text}
            disabled={!timerOn}
            onChange={(e) => onChange(e.target.value)}
            onBlur={onBlur}
          />
          <span className="text-[15px] text-lf-ink2">{t("newGame.options.perPhase")}</span>
        </div>
      </div>
    </div>
  );
}
