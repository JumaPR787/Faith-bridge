"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { GeneratingScreen } from "@/components/GeneratingScreen";
import { Header } from "@/components/Header";
import { StepChildren } from "@/components/steps/StepChildren";
import { StepRecipients } from "@/components/steps/StepRecipients";
import { StepScript } from "@/components/steps/StepScript";
import { StepStyle } from "@/components/steps/StepStyle";
import { prepareVideo, type PipelineStage } from "@/lib/api";
import { sampleProject } from "@/lib/samples";
import { useProject } from "@/lib/store";

const STEPS = ["Destinatarios", "Niños", "Idioma y tono", "Guion"];
const MIN_LOADING_MS = 5200;

export default function CreatePage() {
  const router = useRouter();
  const { project, ready, replace, setAssets } = useProject();
  const [step, setStep] = useState(0);
  const [showErrors, setShowErrors] = useState(false);
  const [gen, setGen] = useState<{ stage: PipelineStage; progress: number } | null>(null);
  const [genError, setGenError] = useState("");

  const namesOk = project.children.every((c) => c.name.trim());
  const canNext = step !== 1 || namesOk;

  function next() {
    if (!canNext) {
      setShowErrors(true);
      return;
    }
    setStep((s) => Math.min(STEPS.length - 1, s + 1));
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  async function generate() {
    setGenError("");
    setGen({ stage: "elves", progress: 0 });
    const started = Date.now();
    try {
      const { assets } = await prepareVideo(project, (stage, progress) => setGen({ stage, progress }));
      const wait = MIN_LOADING_MS - (Date.now() - started);
      if (wait > 0) await new Promise((r) => setTimeout(r, wait));
      setAssets(assets);
      router.push("/resultado");
    } catch {
      setGen(null);
      setGenError("No pudimos preparar el video. Revisa tu conexión e inténtalo otra vez.");
    }
  }

  return (
    <>
      <Header
        right={
          <button
            className="btn btn-ghost !px-4 !py-2 text-sm"
            onClick={() => {
              replace(sampleProject());
              setStep(3);
            }}
          >
            Cargar ejemplo
          </button>
        }
      />
      <main className="mx-auto max-w-5xl px-5 pb-20">
        <nav aria-label="Pasos" className="mb-6">
          <ol className="flex items-center gap-2 overflow-x-auto pb-1">
            {STEPS.map((label, i) => (
              <li key={label} className="flex flex-1 items-center gap-2 whitespace-nowrap">
                <button
                  type="button"
                  disabled={i > step + 1}
                  onClick={() => (i <= step ? setStep(i) : i === step + 1 ? next() : undefined)}
                  aria-current={i === step ? "step" : undefined}
                  className={`flex items-center gap-2 text-sm font-semibold ${i === step ? "text-gold-light" : i < step ? "text-cream" : "text-cream/50"}`}
                >
                  <span className={`grid size-8 place-items-center rounded-full border-2 text-sm font-bold ${i === step ? "border-gold bg-gold text-wood-dark" : i < step ? "border-pine bg-pine text-cream" : "border-cream/30"}`}>
                    {i < step ? "✓" : i + 1}
                  </span>
                  <span className="hidden sm:inline">{label}</span>
                </button>
                {i < STEPS.length - 1 && <span className="h-px flex-1 bg-gold/30" />}
              </li>
            ))}
          </ol>
        </nav>

        <div className="paper p-6 sm:p-9">
          {!ready ? (
            <p className="py-10 text-center">Abriendo el taller…</p>
          ) : (
            <>
              {step === 0 && <StepRecipients />}
              {step === 1 && <StepChildren showErrors={showErrors} />}
              {step === 2 && <StepStyle />}
              {step === 3 && <StepScript />}
            </>
          )}
          {genError && <p role="alert" className="mt-6 rounded-xl bg-red-100 p-4 font-semibold text-red-800">{genError}</p>}
          <div className="mt-10 flex items-center justify-between gap-3">
            <button className="btn btn-ghost-dark" onClick={() => setStep((s) => Math.max(0, s - 1))} disabled={step === 0}>
              ← Atrás
            </button>
            {step < STEPS.length - 1 ? (
              <button className="btn btn-red" onClick={next}>
                Siguiente →
              </button>
            ) : (
              <button className="btn btn-gold" onClick={() => void generate()} disabled={!project.scenes.length || !namesOk}>
                🎬 Generar video
              </button>
            )}
          </div>
          {step === 1 && !namesOk && showErrors && <p role="alert" className="mt-3 text-right text-sm font-semibold text-red-700">Falta el nombre de algún niño.</p>}
        </div>
      </main>
      {gen && <GeneratingScreen stage={gen.stage} progress={gen.progress} />}
    </>
  );
}
