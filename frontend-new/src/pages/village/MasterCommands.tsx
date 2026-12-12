import { useState } from "react";
import { toast } from "sonner";
import { api } from "@/api/client";
import type { S } from "@/api/types";
import { useNow } from "@/lib/useNow";
import { useI18n } from "@/i18n";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from "@/components/ui/alert-dialog";

type Status = S["GameStatusResponse"];
type Command = S["GameCommandRequest"]["command"];

// Commands that change the game irreversibly enough to ask first (their texts are game.confirm.<COMMAND>.*).
const CONFIRM_COMMANDS = ["END_GAME", "PREVIOUS_PHASE", "PREVIOUS_SUBPHASE", "SKIP_DAY"] as const;
type ConfirmCommand = (typeof CONFIRM_COMMANDS)[number];
const isConfirm = (c: Command): c is ConfirmCommand => (CONFIRM_COMMANDS as readonly Command[]).includes(c);

/** Command button; the commands in CONFIRM open an AlertDialog before they are sent. */
function CommandButton({
  command,
  label,
  variant = "outline",
  disabled,
  onSend,
  className,
}: {
  command: Command;
  label: string;
  variant?: "outline" | "destructive" | "default";
  disabled: boolean;
  onSend: (command: Command) => void;
  className?: string;
}) {
  const { t } = useI18n();
  if (!isConfirm(command)) {
    return (
      <Button variant={variant} disabled={disabled} className={className} onClick={() => onSend(command)}>
        {label}
      </Button>
    );
  }
  return (
    <AlertDialog>
      <AlertDialogTrigger asChild>
        <Button variant={variant} disabled={disabled} className={className}>
          {label}
        </Button>
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{t(`game.confirm.${command}.title`)}</AlertDialogTitle>
          <AlertDialogDescription>{t(`game.confirm.${command}.body`)}</AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>{t("common.cancel")}</AlertDialogCancel>
          <AlertDialogAction
            onClick={() => onSend(command)}
            variant={variant === "destructive" ? "destructive" : "default"}
            className={variant === "destructive" ? "border border-lf-wax" : undefined}
          >
            {label}
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}

export function MasterCommands({
  publicId,
  status,
  isMaster,
  canPlay,
  onDone,
}: {
  publicId: string;
  status: Status;
  isMaster: boolean; // may use all commands
  canPlay: boolean; // seated player in MASTER_FREE (may send TIMEOUT)
  onDone: () => void;
}) {
  const { t } = useI18n();
  const now = useNow();
  // raw text of the input: parsed (clamped to 1-10) only when used
  const [minutesText, setMinutesText] = useState("2");
  const minutes = Math.min(10, Math.max(1, Number.parseInt(minutesText, 10)));
  const validMinutes = Number.isFinite(minutes);
  const [busy, setBusy] = useState(false);

  const canTimeout =
    status.settings.includes("MASTER_FREE") &&
    (isMaster || canPlay) &&
    status.deadline !== null &&
    Date.parse(status.deadline) <= now &&
    status.winner === null;

  if (!isMaster && !canTimeout) return null;

  async function send(command: Command, min?: number) {
    setBusy(true);
    try {
      await api.post<Status>(`/game/status/${publicId}`, {
        command,
        ...(min !== undefined ? { minutes: min } : {}),
      });
      toast.success(t("game.master.done"));
      onDone();
    } catch (e) {
      toast.error(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="flex flex-col gap-4">
      {isMaster && (
        <>
          <div className="grid grid-cols-2 gap-2">
            <CommandButton command="PREVIOUS_SUBPHASE" label={t("game.master.backSubphase")} disabled={busy} onSend={send} className="w-full" />
            <CommandButton command="PREVIOUS_PHASE" label={t("game.master.backPhase")} disabled={busy} onSend={send} className="w-full" />
            {/* the backend allows it only in the first day's vote (service/README.md) */}
            {status.round === 1 && status.subphase === "VOTE" && status.winner === null && (
              <CommandButton command="SKIP_DAY" label={t("game.master.skipDay")} disabled={busy} onSend={send} className="col-span-2 w-full" />
            )}
            {status.winner === null && (
              <CommandButton command="END_GAME" label={t("game.master.endGame")} variant="destructive" disabled={busy} onSend={send} className="col-span-2 w-full border border-lf-wax" />
            )}
          </div>

          {status.deadline !== null && (
            <div className="flex flex-wrap items-center gap-2">
              <Input
                type="number"
                min={1}
                max={10}
                className="w-20"
                aria-label={t("game.master.minutes")}
                value={minutesText}
                onChange={(e) => setMinutesText(e.target.value)}
              />
              <Button variant="outline" disabled={busy || !validMinutes} onClick={() => send("TIMER_EXTEND", minutes)}>
                {t("game.master.addMinutes")}
              </Button>
              <Button variant="outline" disabled={busy} onClick={() => send("TIMER_EXPIRE")}>
                {t("game.master.expireTimer")}
              </Button>
            </div>
          )}
        </>
      )}
      {canTimeout && (
        <div>
          <Button disabled={busy} onClick={() => send("TIMEOUT")}>
            {t("game.master.timeout")}
          </Button>
        </div>
      )}
    </div>
  );
}
