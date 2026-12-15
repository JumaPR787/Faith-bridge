import { SantaIllustration } from "./SantaIllustration";
import type { PipelineStage } from "@/lib/api";

const STAGES: { id: PipelineStage; text: string }[] = [
  { id: "elves", text: "Despertando a los elfos del taller" },
  { id: "voice", text: "Afinando la voz de Santa" },
  { id: "avatar", text: "Peinando la barba y el bigote" },
  { id: "compose", text: "Envolviendo regalos y colgando marcos dorados" },
];

export function GeneratingScreen({ stage, progress }: { stage: PipelineStage; progress: number }) {
  const current = STAGES.findIndex((s) => s.id === stage);
  return (
    <div role="status" aria-live="polite" className="fixed inset-0 z-50 overflow-hidden bg-[#050d1f] text-cream">
      <div className="absolute inset-x-0 top-0 h-2/3 opacity-70" style={{ background: "radial-gradient(60% 80% at 30% 0%, rgba(80,255,170,.45), transparent 70%), radial-gradient(50% 70% at 75% 0%, rgba(120,120,255,.4), transparent 70%)", animation: "aurora 9s ease-in-out infinite" }} />
      {Array.from({ length: 60 }, (_, i) => (
        <span key={i} className="absolute rounded-full bg-white" style={{ left: `${(i * 53) % 100}%`, top: `${(i * 29) % 60}%`, width: 2 + (i % 3), height: 2 + (i % 3), animation: `twinkle ${2 + (i % 4)}s ease-in-out ${i % 5}s infinite` }} />
      ))}
      <div className="absolute inset-x-0 bottom-0 h-1/3 bg-gradient-to-t from-white/90 via-[#dfe9f7] to-transparent" />
      <div className="relative mx-auto flex h-full max-w-xl flex-col items-center justify-center px-6 text-center">
        <SantaIllustration className="w-44" talk />
        <h2 className="font-magic mt-4 text-3xl font-bold text-gold-light">Los elfos están preparando tu video</h2>
        <p className="mt-2 text-cream/75">En el Polo Norte esto no tarda casi nada.</p>
        <ul className="mt-8 w-full space-y-3 text-left">
          {STAGES.map((s, i) => {
            const done = i < current || (i === current && progress >= 1);
            const active = i === current && !done;
            return (
              <li key={s.id} className={`flex items-center gap-3 rounded-xl px-4 py-3 transition ${active ? "bg-white/15" : "bg-white/5"} ${i > current ? "opacity-50" : ""}`}>
                <span className={`grid size-7 shrink-0 place-items-center rounded-full text-sm font-bold ${done ? "bg-pine text-cream" : active ? "animate-spin border-2 border-gold border-t-transparent" : "border border-white/30"}`}>
                  {done ? "✓" : ""}
                </span>
                <span className="font-semibold">{s.text}</span>
              </li>
            );
          })}
        </ul>
      </div>
    </div>
  );
}
