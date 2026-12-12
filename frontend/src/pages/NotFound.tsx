import { useEffect } from "react";
import { Link } from "react-router";
import { TreePine } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Ornament, Panel, Seal } from "@/components/lupus";
import { applyTheme } from "@/lib/theme";
import { useI18n } from "@/i18n";

// The page is always night, so the scene uses fixed night colours (not theme tokens).
const C = {
  top: "#0c0a18",
  mid: "#221d38",
  hor: "#4a3b5c",
  moon: "#efe2c4",
  hill: "#1c241f",
  pine: "#1a2a1f",
  pineDark: "#132018",
  pine2: "#1f2a27",
  pine2Dark: "#101816",
  ground: "#1f281e",
  stone: "#3b3346",
  wood: "#6b4a2e",
  wood2: "#4d3420",
  eyes: "#ffd27a",
  lantern: "#ffb35c",
  fog: "rgba(200,190,230,.10)",
};

const STARS: [number, number][] = [[90, 40], [160, 90], [260, 30], [330, 110], [520, 50], [600, 20], [660, 70], [860, 30], [940, 80], [1060, 40], [1120, 120], [480, 120], [230, 150], [1000, 170]];

// Keyframes and the torn-edge clip path have no Tailwind utility.
const KEYFRAMES = `
@keyframes nf-flicker { 0%, 100% { opacity: 1; } 30% { opacity: .7; } 55% { opacity: 1; } 80% { opacity: .8; } }
@keyframes nf-blink { 0%, 92%, 100% { opacity: 1; } 94%, 96% { opacity: 0; } }
.nf-torn { clip-path: polygon(0 3%, 6% 0, 14% 4%, 22% .5%, 31% 3.5%, 40% 0, 49% 4%, 58% 1%, 67% 4%, 76% .5%, 85% 3.5%, 93% 0, 100% 3%, 100% 100%, 0 100%); }
`;

// Pine as in the village scene: two stacked tiers, lit left half and shaded right half, trunk in two browns. Base centre at (x, y).
function Pine({ x, y, h, far = false }: { x: number; y: number; h: number; far?: boolean }) {
  const s = h / 90;
  const lit = far ? C.pine2 : C.pine;
  const dark = far ? C.pine2Dark : C.pineDark;
  return (
    <g transform={`translate(${x - 20 * s} ${y - 90 * s}) scale(${s})`}>
      <rect x={17} y={72} width={3} height={18} fill={C.wood} />
      <rect x={20} y={72} width={3} height={18} fill={C.wood2} />
      <polygon points="20,0 38,46 2,46" fill={lit} />
      <polygon points="20,22 40,76 0,76" fill={lit} />
      <polygon points="20,22 40,76 20,76" fill={dark} />
      <polygon points="20,0 38,46 20,46" fill={dark} />
    </g>
  );
}

// Leaning grave cross standing on y.
function Cross({ x, y, s, rot = 0 }: { x: number; y: number; s: number; rot?: number }) {
  return (
    <g transform={`rotate(${rot} ${x} ${y})`} fill={C.stone}>
      <rect x={x - 3} y={y - s} width={6} height={s} />
      <rect x={x - s * 0.3} y={y - s * 0.72} width={s * 0.6} height={6} />
    </g>
  );
}

function Scene() {
  return (
    <svg viewBox="0 0 1200 420" preserveAspectRatio="xMidYMax slice" className="absolute inset-0 size-full" aria-hidden="true">
      <defs>
        <radialGradient id="nf-moon-halo">
          <stop offset=".35" stopColor={C.moon} stopOpacity={0.25} />
          <stop offset="1" stopColor={C.moon} stopOpacity={0} />
        </radialGradient>
        <radialGradient id="nf-lantern-glow">
          <stop offset="0" stopColor={C.lantern} stopOpacity={0.6} />
          <stop offset="1" stopColor={C.lantern} stopOpacity={0} />
        </radialGradient>
      </defs>
      {STARS.map(([x, y]) => <circle key={`${x}-${y}`} cx={x} cy={y} r={1.6} fill={C.moon} />)}
      <circle cx={860} cy={90} r={125} fill="url(#nf-moon-halo)" />
      <circle cx={860} cy={90} r={46} fill={C.moon} />
      <circle cx={843} cy={77} r={8} fill="#d9caa6" />
      <circle cx={875} cy={105} r={10} fill="#d9caa6" />
      <circle cx={877} cy={71} r={5} fill="#d9caa6" />

      <path d="M0 300 C160 250 300 280 470 300 S820 250 1000 290 S1150 270 1200 280 V420 H0Z" fill={C.hill} />
      <Pine x={90} y={340} h={180} far />
      <Pine x={190} y={342} h={150} far />
      <Pine x={700} y={336} h={160} far />
      <Pine x={930} y={338} h={190} far />
      <Pine x={1060} y={340} h={150} far />

      <path d="M0 352 C200 336 420 350 600 344 S980 334 1200 350 V420 H0Z" fill={C.ground} />
      <Cross x={640} y={360} s={40} rot={-5} />
      <Cross x={200} y={362} s={46} rot={4} />

      <Pine x={40} y={352} h={260} />
      <Pine x={140} y={356} h={200} />
      <Pine x={230} y={360} h={150} />
      <Pine x={850} y={352} h={230} />
      <Pine x={960} y={356} h={280} />
      <Pine x={1120} y={354} h={250} />

      {/* broken signpost: left board intact, right board hanging loose, pointing nowhere */}
      <rect x={428} y={170} width={12} height={190} fill={C.wood2} />
      <path d="M440 184 H350 L330 196 L350 208 H440 Z" fill={C.wood} />
      <g transform="rotate(16 440 236)">
        <path d="M440 226 H530 L552 238 L530 250 H440 Z" fill={C.wood} />
      </g>
      <line x1={396} y1={208} x2={396} y2={230} stroke={C.wood2} strokeWidth={2} />
      <circle cx={396} cy={242} r={70} fill="url(#nf-lantern-glow)" className="motion-safe:animate-[nf-flicker_2.6s_ease-in-out_infinite]" />
      <rect x={388} y={232} width={16} height={20} rx={2} fill={C.lantern} />

      <Cross x={880} y={356} s={44} rot={6} />

      {/* wolf eyes in a bush, blinking */}
      <path d="M-26 0 C-30 -8 -24 -16 -16 -15 C-14 -24 -2 -26 3 -19 C9 -27 22 -22 20 -13 C28 -12 31 -3 26 0 Z" transform="translate(806 362) scale(1.4)" fill={C.pineDark} />
      <circle cx={802} cy={344} r={2.6} fill={C.eyes} className="motion-safe:animate-[nf-blink_6s_ease-in-out_infinite]" />
      <circle cx={814} cy={344} r={2.6} fill={C.eyes} className="motion-safe:animate-[nf-blink_6s_ease-in-out_infinite]" />

      <ellipse cx={600} cy={352} rx={520} ry={22} fill={C.fog} />
    </svg>
  );
}

/** 404 page: night scene in a gilded frame, torn parchment with the message. Forces the dark theme while mounted. */
export function NotFound() {
  const { t } = useI18n();
  useEffect(() => {
    document.documentElement.classList.add("dark");
    return () => applyTheme();
  }, []);

  return (
    <section className="mx-auto w-full max-w-4xl">
      <title>{t("shell.notFound.title")}</title>
      <style>{KEYFRAMES}</style>
      <div className="relative h-72 overflow-hidden rounded-sm border-[3px] border-double border-lf-brass bg-[linear-gradient(to_bottom,#0c0a18,#221d38_60%,#4a3b5c)] shadow-[0_6px_14px_rgba(60,40,20,.18)] sm:h-[26rem]">
        <Scene />
        <p
          aria-hidden="true"
          className="absolute inset-x-0 top-4 text-center font-lf-title text-[clamp(5.5rem,24vw,11rem)] leading-none text-[#efe2c4] [text-shadow:0_3px_14px_rgba(0,0,0,.45)]"
        >
          404
        </p>
      </div>

      <Panel className="nf-torn relative z-10 mx-auto -mt-4 max-w-xl border-t-0 px-6 pt-10 pb-8 text-center sm:-mt-8">
        <div className="flex justify-center">
          <Seal>
            <TreePine className="size-5" aria-hidden="true" />
          </Seal>
        </div>
        <h1 className="mt-4 text-2xl font-bold sm:text-3xl">{t("shell.notFound.heading")}</h1>
        <p className="mt-3 text-[17px] text-lf-ink2 italic">{t("shell.notFound.text")}</p>
        <Ornament className="mx-auto mt-5 max-w-xs" />
        <div className="mt-6 flex flex-col justify-center gap-3 sm:flex-row">
          <Button asChild size="lg" className="min-h-11 w-full sm:w-auto">
            <Link to="/">{t("shell.notFound.home")}</Link>
          </Button>
          <Button asChild variant="outline" size="lg" className="min-h-11 w-full sm:w-auto">
            <Link to="/rules">{t("shell.notFound.rules")}</Link>
          </Button>
        </div>
      </Panel>
    </section>
  );
}
