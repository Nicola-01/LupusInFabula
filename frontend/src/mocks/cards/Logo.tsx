import { cn } from "@/lib/utils";
import type { Size } from "./data";
import { BRASS, LOGO_TEXT, maskStyle, WOLF } from "./fx";

// Lupus logo for the card backs: wolf head + blackletter text. "brass" paints both as brass masks,
// "wolf" keeps the red wolf image and the text in the ink colour. sm shows the wolf only.
export function BackLogo({ size, tone }: { size: Size; tone: "brass" | "wolf" }) {
  const brass = tone === "brass";
  const wolfClass = cn("block aspect-[42/40]", size === "sm" ? "w-[70%]" : "w-[50%]");
  return (
    <div className="flex w-full flex-col items-center gap-1.5">
      {brass ? (
        <span aria-hidden="true" className={wolfClass} style={{ ...maskStyle(WOLF), background: BRASS }} />
      ) : (
        <img src={WOLF} alt="" className={wolfClass} />
      )}
      {size !== "sm" && (
        <span
          aria-hidden="true"
          className="block aspect-[82/40] w-[80%]"
          style={{ ...maskStyle(LOGO_TEXT), background: brass ? BRASS : "var(--lf-ink)" }}
        />
      )}
    </div>
  );
}
