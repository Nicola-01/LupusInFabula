import { Toaster } from "sonner";
import { MessageSeal } from "./Message";

const TOAST_CLASSES = {
  toast: "lf-paper flex w-full items-center gap-3 p-4",
  title: "font-lf-heading text-base font-bold",
  description: "mt-1 text-[15px] leading-snug",
};

/** Sonner toaster in the F message look. Mount once (Layout); existing toast.success/error calls work unchanged. */
export function LfToaster() {
  return (
    <Toaster
      position="bottom-right"
      toastOptions={{ unstyled: true, classNames: TOAST_CLASSES }}
      icons={{
        success: <MessageSeal kind="success" small />,
        error: <MessageSeal kind="error" small />,
        info: <MessageSeal kind="info" small />,
        warning: <MessageSeal kind="warning" small />,
      }}
    />
  );
}
