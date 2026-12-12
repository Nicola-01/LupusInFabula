import { useEffect, useState, type ReactNode } from "react";
import { cn } from "@/lib/utils";
import * as A from "./A";
import * as A2 from "./A2";
import * as A3 from "./A3";
import * as B from "./B";
import * as C from "./C";
import { pngPath, SAMPLES, type Sample } from "./data";

type Variant = { id: string; title: string; Face: typeof A.Face; Back: typeof A.Back };

const VARIANTS: Variant[] = [
  { id: "A", title: "A — Parchment", Face: A.Face, Back: A.Back },
  { id: "A2", title: "A2 — Parchment, faction tint", Face: A2.Face, Back: A2.Back },
  { id: "A3", title: "A3 — Parchment, illuminated window", Face: A3.Face, Back: A3.Back },
  { id: "B", title: "B — Playing card", Face: B.Face, Back: B.Back },
  { id: "C", title: "C — Heraldic", Face: C.Face, Back: C.Back },
];

function Row({ label, children, grid }: { label: string; children: ReactNode; grid?: boolean }) {
  return (
    <div className="mb-8">
      <h3 className="mb-3 text-sm font-bold uppercase tracking-wide text-lf-ink2">{label}</h3>
      <div className={cn(grid ? "grid grid-cols-2 justify-items-center gap-4 sm:grid-cols-4" : "flex flex-wrap items-end gap-4")}>
        {children}
      </div>
    </div>
  );
}

/** Back shown first; a click rotates the card to show the face of the first sample. */
function FlipCard({ v, sample }: { v: Variant; sample: Sample }) {
  const [flipped, setFlipped] = useState(false);
  return (
    <button
      type="button"
      aria-pressed={flipped}
      aria-label={`Flip card (${sample.name})`}
      onClick={() => setFlipped((x) => !x)}
      className="w-52 rounded-[10px] [perspective:800px] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lf-focus"
    >
      <div
        className={cn(
          "relative aspect-[5/7] [transform-style:preserve-3d] motion-safe:transition-transform motion-safe:duration-500",
          flipped && "[transform:rotateY(180deg)]",
        )}
      >
        <div className="absolute inset-0 [backface-visibility:hidden]">
          <v.Back size="lg" className="w-full" />
        </div>
        <div className="absolute inset-0 [transform:rotateY(180deg)] [backface-visibility:hidden]">
          <v.Face sample={sample} size="lg" className="w-full" />
        </div>
      </div>
    </button>
  );
}

function VariantSection({ v }: { v: Variant }) {
  return (
    <section id={v.id} className="scroll-mt-20 border-t border-lf-brass py-8">
      <h2 className="mb-6 font-lf-heading text-xl font-bold">{v.title}</h2>

      <Row label="Large (your card)">
        {SAMPLES.map((s) => (
          <v.Face key={s.role} sample={s} size="lg" />
        ))}
        <v.Back size="lg" />
        <FlipCard v={v} sample={SAMPLES[0]} />
      </Row>

      <Row label="Medium (role picker)" grid>
        {SAMPLES.map((s) => (
          <div key={s.role} className="lf-paper w-fit p-1.5">
            <v.Face sample={s} size="md" />
          </div>
        ))}
      </Row>

      <Row label="Small (summary list)">
        {SAMPLES.map((s) => (
          <div key={s.role} className="flex items-center gap-2">
            <v.Face sample={s} size="sm" />
            <span className="font-lf-heading text-sm font-bold">{s.name}</span>
          </div>
        ))}
      </Row>

      <Row label="On the table">
        <div className="flex flex-wrap items-center gap-3 rounded-lg bg-lf-felt p-4 text-lf-on-felt">
          {SAMPLES.map((s) => (
            <v.Face key={s.role} sample={s} size="sm" className="w-12" />
          ))}
          <v.Back size="sm" className="w-12" />
          <v.Back size="sm" className="w-12" />
        </div>
      </Row>
    </section>
  );
}

export function MockPage() {
  const [dark, setDark] = useState(() => document.documentElement.classList.contains("dark"));
  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
  }, [dark]);

  return (
    <div className="min-h-screen bg-lf-page font-lf-body text-lf-ink">
      <header className="lf-nav sticky top-0 z-20 px-4 py-2">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-2">
          <h1 className="text-base">Role cards</h1>
          <nav className="flex flex-wrap gap-x-3 gap-y-1 text-sm">
            <a href="#current" className="underline underline-offset-2 hover:text-lf-nav-brass">Current</a>
            {VARIANTS.map((v) => (
              <a key={v.id} href={`#${v.id}`} className="underline underline-offset-2 hover:text-lf-nav-brass">
                {v.id}
              </a>
            ))}
          </nav>
          <button
            type="button"
            aria-pressed={dark}
            onClick={() => setDark((d) => !d)}
            className="rounded-md border border-lf-nav-brass px-2.5 py-1 text-sm hover:bg-lf-nav-brass hover:text-lf-nav"
          >
            Dark mode
          </button>
        </div>
      </header>

      <main className="mx-auto max-w-5xl px-4">
        <section id="current" className="scroll-mt-20 py-8">
          <h2 className="mb-6 font-lf-heading text-xl font-bold">Current (PNG)</h2>
          <div className="flex flex-wrap items-end gap-4">
            {SAMPLES.map((s) => (
              <figure key={s.role} className="flex flex-col items-center gap-1">
                <img src={pngPath(s.role)} alt={s.name} className="w-52 rounded-[10px]" />
                <figcaption className="text-sm">{s.name}</figcaption>
              </figure>
            ))}
            <figure className="flex flex-col items-center gap-1">
              <img src="/media/cards/back.png" alt="Card back" className="w-52 rounded-[10px]" />
              <figcaption className="text-sm">Back</figcaption>
            </figure>
          </div>
        </section>

        {VARIANTS.map((v) => (
          <VariantSection key={v.id} v={v} />
        ))}
      </main>
    </div>
  );
}
