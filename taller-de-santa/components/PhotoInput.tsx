"use client";

import { useId, useRef, useState } from "react";
import { fileToDataUrl } from "@/lib/image";

interface Props {
  value?: string;
  onChange: (dataUrl?: string) => void;
  label: string;
  hint?: string;
  /** Clase de aspecto de la miniatura. */
  aspect?: string;
}

export function PhotoInput({ value, onChange, label, hint, aspect = "aspect-[4/5]" }: Props) {
  const id = useId();
  const inputRef = useRef<HTMLInputElement>(null);
  const [error, setError] = useState("");
  const [over, setOver] = useState(false);

  async function handle(file?: File) {
    if (!file) return;
    setError("");
    try {
      onChange(await fileToDataUrl(file));
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo cargar la foto");
    }
  }

  return (
    <div>
      <label htmlFor={id} className="label-magic mb-1.5 block text-sm">
        {label}
      </label>
      <div
        onDragOver={(e) => {
          e.preventDefault();
          setOver(true);
        }}
        onDragLeave={() => setOver(false)}
        onDrop={(e) => {
          e.preventDefault();
          setOver(false);
          void handle(e.dataTransfer.files[0]);
        }}
        className={`relative grid ${aspect} w-full max-w-[220px] place-items-center overflow-hidden rounded-xl border-2 border-dashed text-center transition ${
          over ? "border-cranberry bg-cranberry/10" : "border-[#c9a35a] bg-[#fffaf0]"
        }`}
      >
        {value ? (
          // eslint-disable-next-line @next/next/no-img-element
          <img src={value} alt={label} className="absolute inset-0 size-full object-cover" />
        ) : (
          <button type="button" onClick={() => inputRef.current?.click()} className="flex flex-col items-center gap-2 p-3 text-sm text-[#7a5a30]">
            <span className="text-3xl" aria-hidden>📷</span>
            <span className="font-semibold">Subir foto</span>
            <span className="text-xs opacity-75">o arrástrala aquí</span>
          </button>
        )}
        <input id={id} ref={inputRef} type="file" accept="image/*" className="sr-only" onChange={(e) => void handle(e.target.files?.[0])} />
      </div>
      <div className="mt-2 flex gap-2 text-sm">
        <button type="button" className="font-semibold text-cranberry underline-offset-2 hover:underline" onClick={() => inputRef.current?.click()}>
          {value ? "Cambiar" : "Elegir archivo"}
        </button>
        {value && (
          <button type="button" className="text-[#7a5a30] underline-offset-2 hover:underline" onClick={() => onChange(undefined)}>
            Quitar
          </button>
        )}
      </div>
      {hint && <p className="mt-1 text-xs text-[#7a5a30]">{hint}</p>}
      {error && <p role="alert" className="mt-1 text-xs font-semibold text-cranberry">{error}</p>}
    </div>
  );
}
