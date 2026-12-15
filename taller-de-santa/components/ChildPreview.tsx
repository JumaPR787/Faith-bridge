"use client";

import type { Child } from "@/lib/types";

/** Vista previa en vivo de la tarjeta del niño (HTML/CSS; el video usa el mismo diseño). */
export function ChildPreview({ child }: { child: Child }) {
  const name = child.name.trim() || "Nombre del niño";
  const tags = [
    ...child.interests.slice(0, 3).map((t) => ({ t: t.es, k: "i" })),
    ...child.strengths.slice(0, 2).map((t) => ({ t: "★ " + t.es, k: "s" })),
    ...(child.occasion.kind === "birthday" ? [{ t: "✦ ¡Cumpleaños pronto!", k: "o" }] : []),
    ...(child.occasion.kind === "other" && child.occasion.note.trim() ? [{ t: "✦ " + child.occasion.note.trim(), k: "o" }] : []),
  ];
  return (
    <div className="rounded-2xl border border-gold/50 bg-gradient-to-b from-[#47291a] to-[#1c0f08] p-5 text-cream shadow-2xl">
      <p className="mb-3 text-center text-[11px] font-semibold uppercase tracking-[.3em] text-gold-light">Vista previa de la tarjeta</p>
      <div className="mx-auto w-44">
        <div className="gold-frame">
          <div className="mat">
            <div className="relative aspect-[4/5] overflow-hidden bg-gradient-to-b from-pine to-pine-dark">
              {child.photo ? (
                // eslint-disable-next-line @next/next/no-img-element
                <img src={child.photo} alt={`Foto de ${name}`} className="absolute inset-0 size-full object-cover" />
              ) : (
                <span className="font-magic absolute inset-0 grid place-items-center text-6xl font-bold text-gold-light/80">
                  {(child.name.trim()[0] ?? "★").toUpperCase()}
                </span>
              )}
            </div>
          </div>
        </div>
      </div>
      <p className="font-magic mx-auto mt-5 w-fit max-w-full truncate rounded-lg border-2 border-gold bg-wood px-6 py-2 text-center text-2xl font-bold text-cream shadow-lg">
        {name}
      </p>
      {tags.length > 0 && (
        <ul className="mt-4 flex flex-wrap justify-center gap-2">
          {tags.map((x, i) => (
            <li
              key={i}
              className={`rounded-full border border-gold px-3 py-1 text-xs font-semibold ${
                x.k === "i" ? "bg-cream text-wood-dark" : x.k === "s" ? "bg-pine text-cream" : "bg-cranberry text-cream"
              }`}
            >
              {x.t}
            </li>
          ))}
        </ul>
      )}
      <div className="mt-5 rounded-xl bg-parchment p-4 text-center text-wood-dark shadow-inner">
        <p className="text-[10px] font-bold uppercase tracking-[.3em] text-gold-dark">Pista secreta</p>
        <p className="font-magic mt-1 text-base italic">
          {child.giftClue.trim() ? `“${child.giftClue.trim()}”` : "Aquí aparecerá la pista del regalo…"}
        </p>
      </div>
    </div>
  );
}
