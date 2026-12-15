"use client";

import { useEffect, useRef, useState } from "react";
import { fetchScript } from "@/lib/api";
import { useProject } from "@/lib/store";
import { estimateDuration, scriptFingerprint } from "@/lib/utils";

const KIND_NAME = { greeting: "Saludo desde el taller", child: "Tarjeta del niño", clue: "Pista secreta", closing: "Mensaje final" } as const;

export function StepScript() {
  const { project, update } = useProject();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [providerName, setProviderName] = useState("");
  const requested = useRef("");
  const fingerprint = scriptFingerprint(project);

  async function generate() {
    setLoading(true);
    setError("");
    try {
      const { provider, scenes } = await fetchScript(project);
      setProviderName(provider);
      update({ scenes, scenesSource: fingerprint });
    } catch {
      setError("Los elfos no pudieron escribir el guion. Inténtalo de nuevo.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (project.scenesSource !== fingerprint && requested.current !== fingerprint) {
      requested.current = fingerprint;
      void generate();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [fingerprint]);

  const total = project.scenes.reduce((a, s) => a + estimateDuration(s.text), 0);
  const edit = (id: string, patch: { label?: string; text?: string }) =>
    update((p) => ({ ...p, scenes: p.scenes.map((s) => (s.id === id ? { ...s, ...patch } : s)) }));

  return (
    <div>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-3xl font-bold">Revisa el guion de Santa</h2>
          <p className="mt-2 text-[#5a3a22]">
            Cuatro momentos: saludo → tarjeta de cada niño → pistas → mensaje final. Edita lo que quieras.
          </p>
        </div>
        <button type="button" className="btn btn-ghost-dark text-sm" onClick={() => void generate()} disabled={loading}>
          ↻ Regenerar guion
        </button>
      </div>

      {loading && (
        <p role="status" className="mt-6 animate-pulse rounded-xl bg-gold/20 p-4 text-center font-semibold">
          Los elfos están escribiendo el guion…
        </p>
      )}
      {error && <p role="alert" className="mt-6 rounded-xl bg-red-100 p-4 font-semibold text-red-800">{error}</p>}

      {!loading && project.scenes.length > 0 && (
        <>
          <p className="mt-4 text-sm text-[#7a5a30]">
            Duración estimada: {Math.floor(total / 60)}:{String(Math.round(total % 60)).padStart(2, "0")} · {project.scenes.length} escenas
            {providerName && ` · guion: ${providerName === "mock" ? "plantillas (modo demostración)" : providerName}`}
          </p>
          <ol className="mt-4 space-y-4">
            {project.scenes.map((s, i) => {
              const child = project.children.find((c) => c.id === s.childId);
              return (
                <li key={s.id} className="rounded-2xl border border-[#c9a35a] bg-[#fffaf0] p-4">
                  <div className="mb-3 flex flex-wrap items-center gap-2 text-xs font-bold uppercase tracking-widest text-gold-dark">
                    <span className="grid size-6 place-items-center rounded-full bg-cranberry text-cream">{i + 1}</span>
                    {KIND_NAME[s.kind]}
                    {child && <span className="text-cranberry">· {child.name || "…"}</span>}
                    <span className="ml-auto rounded-full border border-[#c9a35a] px-2 py-0.5 text-[10px] text-[#5a3a22]">
                      {s.lang === "es" ? "ES" : "EN"} · ~{Math.round(estimateDuration(s.text))} s
                    </span>
                  </div>
                  <label className="label-magic mb-1 block text-xs" htmlFor={`label-${s.id}`}>Título en pantalla</label>
                  <input id={`label-${s.id}`} className="field font-magic !text-lg font-bold" value={s.label} maxLength={50} onChange={(e) => edit(s.id, { label: e.target.value })} />
                  <label className="label-magic mb-1 mt-3 block text-xs" htmlFor={`text-${s.id}`}>Lo que dice Santa (también son los subtítulos)</label>
                  <textarea id={`text-${s.id}`} className="field min-h-28 resize-y leading-relaxed" value={s.text} maxLength={900} onChange={(e) => edit(s.id, { text: e.target.value })} />
                </li>
              );
            })}
          </ol>
        </>
      )}
    </div>
  );
}
