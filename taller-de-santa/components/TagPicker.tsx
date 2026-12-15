"use client";

import { useState } from "react";
import type { Tag } from "@/lib/types";

interface Props {
  options: Tag[];
  value: Tag[];
  onChange: (v: Tag[]) => void;
  variant?: "interest" | "strength";
  placeholder: string;
}

export function TagPicker({ options, value, onChange, variant = "interest", placeholder }: Props) {
  const [custom, setCustom] = useState("");
  const has = (t: Tag) => value.some((v) => v.es === t.es && v.en === t.en);
  const toggle = (t: Tag) => onChange(has(t) ? value.filter((v) => !(v.es === t.es && v.en === t.en)) : [...value, t]);
  const customs = value.filter((v) => !options.some((o) => o.es === v.es && o.en === v.en));

  function addCustom() {
    const text = custom.trim();
    if (!text || value.length >= 8) return;
    if (!has({ es: text, en: text })) onChange([...value, { es: text, en: text }]);
    setCustom("");
  }

  return (
    <div>
      <div className="flex flex-wrap gap-2">
        {[...options, ...customs].map((t) => (
          <button
            key={t.es + t.en}
            type="button"
            aria-pressed={has(t)}
            onClick={() => toggle(t)}
            className={`chip ${variant === "strength" ? "chip-strength" : ""}`}
          >
            {has(t) && <span aria-hidden>✓</span>}
            {t.es}
          </button>
        ))}
      </div>
      <div className="mt-3 flex gap-2">
        <input
          className="field"
          value={custom}
          placeholder={placeholder}
          onChange={(e) => setCustom(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter") {
              e.preventDefault();
              addCustom();
            }
          }}
          maxLength={40}
        />
        <button type="button" className="btn btn-ghost-dark !px-4 !py-2 text-sm" onClick={addCustom} disabled={!custom.trim()}>
          Añadir
        </button>
      </div>
    </div>
  );
}
