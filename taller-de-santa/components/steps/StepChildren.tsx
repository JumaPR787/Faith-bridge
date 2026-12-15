"use client";

import { useState } from "react";
import { ChildPreview } from "@/components/ChildPreview";
import { PhotoInput } from "@/components/PhotoInput";
import { TagPicker } from "@/components/TagPicker";
import { CLUE_IDEAS, INTEREST_OPTIONS, STRENGTH_OPTIONS } from "@/lib/samples";
import { useProject } from "@/lib/store";
import type { Child } from "@/lib/types";

export function StepChildren({ showErrors }: { showErrors: boolean }) {
  const { project, update } = useProject();
  const [active, setActive] = useState(0);
  const idx = Math.min(active, project.children.length - 1);
  const child = project.children[idx];

  const patch = (p: Partial<Child>) =>
    update((pr) => ({ ...pr, children: pr.children.map((c, i) => (i === idx ? { ...c, ...p } : c)) }));

  return (
    <div>
      <h2 className="text-3xl font-bold">Cuéntanos de cada niño</h2>
      <p className="mt-2 text-[#5a3a22]">Mientras más detalles, más personal se sentirá el mensaje de Santa.</p>

      {project.children.length > 1 && (
        <div role="tablist" aria-label="Niños" className="mt-5 flex flex-wrap gap-2">
          {project.children.map((c, i) => {
            const missing = showErrors && !c.name.trim();
            return (
              <button
                key={c.id}
                role="tab"
                aria-selected={i === idx}
                onClick={() => setActive(i)}
                className={`font-magic rounded-full border-2 px-5 py-2 text-lg font-bold transition ${
                  i === idx ? "border-cranberry bg-cranberry text-cream" : "border-[#c9a35a] bg-[#fffaf0] text-wood hover:border-cranberry"
                } ${missing ? "ring-2 ring-red-500" : ""}`}
              >
                {c.name.trim() || `Niño ${i + 1}`}
              </button>
            );
          })}
        </div>
      )}

      <div className="mt-6 grid gap-8 lg:grid-cols-[1fr_300px]">
        <div className="space-y-6">
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="child-name" className="label-magic mb-1.5 block text-sm">Nombre</label>
              <input
                id="child-name"
                className={`field ${showErrors && !child.name.trim() ? "!border-red-500" : ""}`}
                value={child.name}
                maxLength={30}
                placeholder="Ej. Sofía"
                onChange={(e) => patch({ name: e.target.value })}
              />
              {showErrors && !child.name.trim() && <p role="alert" className="mt-1 text-xs font-semibold text-red-700">Escribe el nombre del niño.</p>}
            </div>
            <div>
              <label htmlFor="child-phonetic" className="label-magic mb-1.5 block text-sm">Pronunciación (opcional)</label>
              <input
                id="child-phonetic"
                className="field"
                value={child.phonetic}
                maxLength={40}
                placeholder="Ej. So-fí-a"
                onChange={(e) => patch({ phonetic: e.target.value })}
              />
              <p className="mt-1 text-xs text-[#7a5a30]">Solo cambia cómo suena la voz; los subtítulos muestran el nombre real.</p>
            </div>
          </div>

          <PhotoInput
            label="Foto del niño (para el marco dorado)"
            value={child.photo}
            onChange={(photo) => patch({ photo })}
            hint="Mejor una foto de rostro, con buena luz. Se queda en tu navegador."
          />

          <div>
            <p className="label-magic mb-2 text-sm">Gustos e intereses</p>
            <TagPicker options={INTEREST_OPTIONS} value={child.interests} onChange={(interests) => patch({ interests })} placeholder="Otro gusto: Minecraft, ballet…" />
          </div>

          <div>
            <p className="label-magic mb-2 text-sm">Cualidades y logros</p>
            <TagPicker
              options={STRENGTH_OPTIONS}
              variant="strength"
              value={child.strengths}
              onChange={(strengths) => patch({ strengths })}
              placeholder="Otro logro: nadar sin flotador…"
            />
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="occasion" className="label-magic mb-1.5 block text-sm">Ocasión especial</label>
              <select
                id="occasion"
                className="field"
                value={child.occasion.kind}
                onChange={(e) => patch({ occasion: { ...child.occasion, kind: e.target.value as Child["occasion"]["kind"] } })}
              >
                <option value="none">Ninguna</option>
                <option value="birthday">Cumpleaños cercano</option>
                <option value="other">Otra (escríbela)</option>
              </select>
            </div>
            {child.occasion.kind === "other" && (
              <div>
                <label htmlFor="occasion-note" className="label-magic mb-1.5 block text-sm">¿Cuál?</label>
                <input
                  id="occasion-note"
                  className="field"
                  value={child.occasion.note}
                  maxLength={80}
                  placeholder="Ej. empezó la escuela nueva"
                  onChange={(e) => patch({ occasion: { ...child.occasion, note: e.target.value } })}
                />
              </div>
            )}
          </div>

          <div>
            <label htmlFor="clue" className="label-magic mb-1.5 block text-sm">Pista secreta del regalo</label>
            <textarea
              id="clue"
              className="field min-h-20 resize-y"
              value={child.giftClue}
              maxLength={140}
              placeholder="Ej. te llevará a un mundo de aventuras"
              onChange={(e) => patch({ giftClue: e.target.value })}
            />
            <div className="mt-2 flex flex-wrap items-center gap-2">
              <span className="text-xs text-[#7a5a30]">Una frase enigmática, sin decir qué es.</span>
              <button
                type="button"
                className="chip text-xs"
                onClick={() => patch({ giftClue: CLUE_IDEAS[Math.floor(Math.random() * CLUE_IDEAS.length)] })}
              >
                ✨ Inspírame
              </button>
            </div>
          </div>
        </div>

        <aside className="lg:sticky lg:top-6 lg:self-start" aria-label="Vista previa">
          <ChildPreview child={child} />
        </aside>
      </div>

      <hr className="my-8 border-[#c9a35a]/60" />
      <div className="grid gap-4 sm:grid-cols-[220px_1fr] sm:items-start">
        <PhotoInput
          label="Foto familiar o con Santa (cierre)"
          aspect="aspect-[3/2]"
          value={project.groupPhoto}
          onChange={(groupPhoto) => update({ groupPhoto })}
        />
        <p className="text-sm text-[#5a3a22]">
          Aparece en el marco dorado del mensaje final. Si no subes una, usaremos las fotos de los niños juntas.
        </p>
      </div>
    </div>
  );
}
