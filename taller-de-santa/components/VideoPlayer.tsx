"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { SantaPlayer, type PlayerState } from "@/lib/player";
import type { Project, VideoAssets } from "@/lib/types";

const fmt = (s: number) => `${Math.floor(s / 60)}:${String(Math.floor(s % 60)).padStart(2, "0")}`;

export function VideoPlayer({ project, assets }: { project: Project; assets: VideoAssets }) {
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const playerRef = useRef<SantaPlayer | null>(null);
  const [state, setState] = useState<PlayerState | null>(null);
  const [subs, setSubs] = useState(true);
  const [voice, setVoice] = useState(true);
  const [music, setMusic] = useState(true);
  const [recProgress, setRecProgress] = useState<number | null>(null);
  const [file, setFile] = useState<{ blob: Blob; ext: "mp4" | "webm" } | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [format, setFormat] = useState("MP4");

  useEffect(() => {
    const mp4 = typeof MediaRecorder !== "undefined" && MediaRecorder.isTypeSupported("video/mp4;codecs=avc1.42E01E,mp4a.40.2");
    setFormat(mp4 ? "MP4" : "WebM");
  }, []);

  const view = useMemo(
    () => ({ children: project.children, scenes: project.scenes, groupPhoto: project.groupPhoto, familyName: project.familyName }),
    [project.children, project.scenes, project.groupPhoto, project.familyName],
  );

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const player = new SantaPlayer(canvas, view, assets, setState);
    playerRef.current = player;
    void player.init();
    return () => {
      player.destroy();
      playerRef.current = null;
    };
  }, [view, assets]);

  
  const p = playerRef.current;
  const recording = recProgress !== null;

  async function download() {
    if (!p) return;
    setError("");
    setNotice("");
    setRecProgress(0);
    try {
      const out = await p.record(setRecProgress);
      setFile({ blob: out.blob, ext: out.ext });
      triggerDownload(out.blob, out.ext);
    } catch (e) {
      setError(e instanceof Error ? e.message : "No se pudo grabar el video");
    } finally {
      setRecProgress(null);
    }
  }

  function triggerDownload(blob: Blob, ext: string) {
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = `mensaje-de-santa.${ext}`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(a.href), 4000);
  }

  async function shareWhatsApp() {
    const names = project.children.map((c) => c.name).join(" y ");
    const text = `🎅 ¡Santa tiene un mensaje para ${names}! ✨ Mira el video navideño que preparamos con Taller de Santa.`;
    if (file) {
      const f = new File([file.blob], `mensaje-de-santa.${file.ext}`, { type: file.blob.type });
      if (navigator.canShare?.({ files: [f] })) {
        try {
          await navigator.share({ files: [f], text });
          return;
        } catch {
          /* cancelado: seguimos al enlace */
        }
      }
    }
    window.open(`https://wa.me/?text=${encodeURIComponent(text)}`, "_blank", "noopener");
    setNotice(file ? "Adjunta el archivo descargado en el chat de WhatsApp." : "Descarga el video primero y adjúntalo en el chat de WhatsApp.");
  }

  return (
    <div>
      <div className="relative overflow-hidden rounded-2xl border-2 border-gold shadow-[0_0_0_6px_rgba(36,19,10,.6),0_30px_60px_rgba(0,0,0,.6)]">
        <canvas ref={canvasRef} className="block aspect-video w-full bg-black" aria-label="Video de Santa" />
        {state && !state.playing && !recording && (
          <button
            onClick={() => p?.play()}
            className="absolute inset-0 grid place-items-center bg-black/35 transition hover:bg-black/20"
            aria-label={state.ended ? "Ver de nuevo" : "Reproducir"}
          >
            <span className="grid size-24 place-items-center rounded-full bg-gold text-4xl text-wood-dark shadow-2xl ring-4 ring-gold-light/60">
              {state.ended ? "↻" : "▶"}
            </span>
          </button>
        )}
        {recording && (
          <div className="absolute inset-x-0 bottom-0 bg-black/70 p-3 text-center text-sm font-semibold">
            Grabando el video… {Math.round((recProgress ?? 0) * 100)}% — no cambies de pestaña
            <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-white/20">
              <div className="h-full bg-gold transition-all" style={{ width: `${(recProgress ?? 0) * 100}%` }} />
            </div>
          </div>
        )}
      </div>

      {state && (
        <div className="mt-4 flex flex-wrap items-center gap-3">
          <button className="btn btn-gold !px-5 !py-2" onClick={() => (state.playing ? p?.pause() : p?.play())} disabled={recording}>
            {state.playing ? "❚❚ Pausa" : "▶ Reproducir"}
          </button>
          <div className="min-w-40 flex-1" role="progressbar" aria-valuenow={Math.round(state.elapsed)} aria-valuemax={Math.round(state.total)} aria-label="Progreso">
            <div className="h-2 overflow-hidden rounded-full bg-white/15">
              <div className="h-full bg-gold" style={{ width: `${(state.elapsed / Math.max(1, state.total)) * 100}%` }} />
            </div>
          </div>
          <span className="text-sm tabular-nums text-cream/70">{fmt(state.elapsed)} / {fmt(state.total)}</span>
          <Toggle label="Subtítulos" on={subs} onChange={(v) => { setSubs(v); p?.setSubtitles(v); }} />
          <Toggle label="Voz" on={voice} onChange={(v) => { setVoice(v); p?.setVoice(v); }} />
          <Toggle label="Música" on={music} onChange={(v) => { setMusic(v); p?.setMusic(v); }} />
        </div>
      )}

      {state && (
        <ol className="mt-4 flex flex-wrap gap-2" aria-label="Escenas">
          {project.scenes.map((s, i) => (
            <li key={s.id}>
              <button
                onClick={() => p?.seek(i)}
                disabled={recording}
                aria-current={i === state.sceneIndex ? "true" : undefined}
                className={`rounded-full border px-3 py-1 text-xs font-semibold transition ${i === state.sceneIndex ? "border-gold bg-gold text-wood-dark" : "border-gold/40 text-cream/80 hover:border-gold"}`}
              >
                {i + 1}. {s.kind === "child" || s.kind === "clue" ? `${s.kind === "child" ? "Tarjeta" : "Pista"} · ${project.children.find((c) => c.id === s.childId)?.name ?? ""}` : s.kind === "greeting" ? "Saludo" : "Cierre"}
              </button>
            </li>
          ))}
        </ol>
      )}

      <div className="mt-6 flex flex-wrap gap-3">
        <button className="btn btn-red" onClick={() => void download()} disabled={recording}>
          ⬇ {file ? `Descargar de nuevo (${file.ext.toUpperCase()})` : `Descargar video ${format}`}
        </button>
        <button className="btn btn-gold" onClick={() => void shareWhatsApp()} disabled={recording}>
          Compartir por WhatsApp
        </button>
      </div>
      {error && <p role="alert" className="mt-3 rounded-lg bg-red-900/60 p-3 text-sm font-semibold">{error}</p>}
      {notice && <p role="status" className="mt-3 rounded-lg bg-gold/20 p-3 text-sm">{notice}</p>}
      <p className="mt-4 max-w-3xl text-xs leading-relaxed text-cream/50">
        Modo demostración: la voz de la vista previa es la del navegador y no se incluye en el archivo; el archivo lleva imagen,
        subtítulos y música. El video se graba en tiempo real y el formato (MP4 o WebM) depende de tu navegador. Con ElevenLabs y
        HeyGen conectados en el servidor, la voz y el avatar reales se integran en el video.
      </p>
    </div>
  );
}

function Toggle({ label, on, onChange }: { label: string; on: boolean; onChange: (v: boolean) => void }) {
  return (
    <button type="button" aria-pressed={on} onClick={() => onChange(!on)} className={`rounded-full border px-3 py-1 text-xs font-semibold ${on ? "border-gold bg-gold/20 text-gold-light" : "border-white/20 text-cream/50"}`}>
      {label}: {on ? "sí" : "no"}
    </button>
  );
}
