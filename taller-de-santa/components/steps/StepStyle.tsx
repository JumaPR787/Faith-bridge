"use client";

import { useProject } from "@/lib/store";
import type { BilingualOrder, LanguageMode, Tone } from "@/lib/types";

const LANGS: { v: LanguageMode; t: string; d: string }[] = [
  { v: "es", t: "Español", d: "Todo el video en español" },
  { v: "en", t: "English", d: "The whole video in English" },
  { v: "bilingual", t: "Bilingüe", d: "Saludo y pistas en un idioma, cierre en el otro" },
];

const TONES: { v: Tone; t: string; d: string; icon: string }[] = [
  { v: "warm", t: "Cariñoso", d: "Cálido y tierno, como un abrazo", icon: "🤗" },
  { v: "playful", t: "Divertido", d: "Bromas, risas y mucha energía", icon: "😄" },
  { v: "magical", t: "Mágico", d: "Solemne y lleno de fantasía", icon: "✨" },
];

function Option({ selected, onClick, children }: { selected: boolean; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      aria-pressed={selected}
      onClick={onClick}
      className={`rounded-2xl border-2 p-4 text-left transition ${
        selected ? "border-cranberry bg-cranberry/10 shadow-lg" : "border-[#c9a35a] bg-[#fffaf0] hover:border-cranberry"
      }`}
    >
      {children}
    </button>
  );
}

export function StepStyle() {
  const { project, update } = useProject();
  return (
    <div className="space-y-8">
      <div>
        <h2 className="text-3xl font-bold">Idioma y estilo del mensaje</h2>
        <p className="mt-2 text-[#5a3a22]">Define cómo habla Santa y en qué idioma.</p>
      </div>

      <section>
        <h3 className="label-magic mb-3 text-lg">Idioma</h3>
        <div className="grid gap-3 sm:grid-cols-3">
          {LANGS.map((l) => (
            <Option key={l.v} selected={project.languageMode === l.v} onClick={() => update({ languageMode: l.v })}>
              <span className="font-magic block text-xl font-bold">{l.t}</span>
              <span className="text-sm text-[#5a3a22]">{l.d}</span>
            </Option>
          ))}
        </div>
        {project.languageMode === "bilingual" && (
          <div className="mt-4 flex flex-wrap items-center gap-3">
            <span className="label-magic text-sm">Orden:</span>
            {(["es-en", "en-es"] as BilingualOrder[]).map((o) => (
              <button key={o} type="button" aria-pressed={project.bilingualOrder === o} onClick={() => update({ bilingualOrder: o })} className="chip !px-4">
                {o === "es-en" ? "Saludo y pistas en español → cierre en inglés" : "Saludo y pistas en inglés → cierre en español"}
              </button>
            ))}
          </div>
        )}
      </section>

      <section>
        <h3 className="label-magic mb-3 text-lg">Tono de Santa</h3>
        <div className="grid gap-3 sm:grid-cols-3">
          {TONES.map((t) => (
            <Option key={t.v} selected={project.tone === t.v} onClick={() => update({ tone: t.v })}>
              <span className="text-2xl" aria-hidden>{t.icon}</span>
              <span className="font-magic block text-xl font-bold">{t.t}</span>
              <span className="text-sm text-[#5a3a22]">{t.d}</span>
            </Option>
          ))}
        </div>
      </section>

      <section className="grid gap-4 sm:grid-cols-2">
        <div>
          <label htmlFor="family" className="label-magic mb-1.5 block text-sm">Firma de la familia (opcional)</label>
          <input id="family" className="field" value={project.familyName} maxLength={40} placeholder="Ej. Familia Rivera" onChange={(e) => update({ familyName: e.target.value })} />
        </div>
        <div className="sm:col-span-2">
          <label htmlFor="closing" className="label-magic mb-1.5 block text-sm">Mensaje final de mamá y papá (opcional)</label>
          <textarea
            id="closing"
            className="field min-h-20 resize-y"
            value={project.closingNote}
            maxLength={200}
            placeholder="Ej. Los queremos con todo el corazón. ¡Feliz Navidad!"
            onChange={(e) => update({ closingNote: e.target.value })}
          />
          <p className="mt-1 text-xs text-[#7a5a30]">Santa lo leerá justo antes de despedirse.</p>
        </div>
      </section>
    </div>
  );
}
