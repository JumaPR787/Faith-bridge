"use client";

import { emptyChild } from "@/lib/samples";
import { useProject } from "@/lib/store";

const OPTIONS = [
  { n: 1, title: "Un niño", text: "Un video solo para él o ella", icon: "🧒" },
  { n: 2, title: "Dos hermanos", text: "Cada uno con su propio bloque", icon: "👧🧒" },
  { n: 3, title: "Tres hermanos", text: "Una tarjeta para cada uno", icon: "👧🧒👶" },
  { n: 4, title: "Cuatro o más", text: "Hasta cinco niños por video", icon: "👨‍👩‍👧‍👦" },
];

export function StepRecipients() {
  const { project, update } = useProject();
  const count = project.children.length;

  function setCount(n: number) {
    update((p) => {
      const children = p.children.slice(0, n);
      while (children.length < n) children.push(emptyChild());
      return { ...p, children };
    });
  }

  return (
    <div>
      <h2 className="text-3xl font-bold">¿Para quién es el video?</h2>
      <p className="mt-2 text-[#5a3a22]">Santa saludará a cada niño por su nombre. Elige cuántos aparecerán.</p>
      <div className="mt-6 grid gap-4 sm:grid-cols-2">
        {OPTIONS.map((o) => {
          const selected = o.n === 4 ? count >= 4 : count === o.n;
          return (
            <button
              key={o.n}
              type="button"
              aria-pressed={selected}
              onClick={() => setCount(o.n)}
              className={`rounded-2xl border-2 p-5 text-left transition ${
                selected ? "border-cranberry bg-cranberry/10 shadow-lg" : "border-[#c9a35a] bg-[#fffaf0] hover:border-cranberry"
              }`}
            >
              <span className="text-3xl" aria-hidden>{o.icon}</span>
              <span className="font-magic mt-2 block text-xl font-bold">{o.title}</span>
              <span className="text-sm text-[#5a3a22]">{o.text}</span>
            </button>
          );
        })}
      </div>
      {count >= 4 && (
        <div className="mt-5 flex items-center gap-3">
          <span className="label-magic text-sm">Cantidad de niños</span>
          {[4, 5].map((n) => (
            <button key={n} type="button" aria-pressed={count === n} onClick={() => setCount(n)} className="chip !px-4">
              {n}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
