import type { Project, Scene, VideoAssets } from "./types";
import { speechText } from "./utils";

async function json<T>(res: Response): Promise<T> {
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return (await res.json()) as T;
}

export async function fetchScript(p: Project): Promise<{ provider: string; scenes: Scene[] }> {
  const { children, languageMode, bilingualOrder, tone, familyName, closingNote } = p;
  return json(
    await fetch("/api/script", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        // Las fotos se quedan en el navegador.
        children: children.map((c) => ({ ...c, photo: undefined })),
        languageMode,
        bilingualOrder,
        tone,
        familyName,
        closingNote,
      }),
    }),
  );
}

export type PipelineStage = "elves" | "voice" | "avatar" | "compose";

/**
 * Preparación del video: voz por escena, clips de avatar y manifiesto de composición.
 * Con proveedores mock es rápido; con reales descarga audio/video por escena.
 */
export async function prepareVideo(
  p: Project,
  onProgress: (stage: PipelineStage, fraction: number) => void,
): Promise<{ assets: VideoAssets; providers: Record<string, string> }> {
  const assets: VideoAssets = { audio: {} };
  onProgress("elves", 0);
  const render = await json<{ providers: Record<string, string> }>(
    await fetch("/api/render", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ children: p.children.map((c) => ({ ...c, photo: undefined })), scenes: p.scenes }),
    }),
  );
  onProgress("elves", 1);

  for (let i = 0; i < p.scenes.length; i++) {
    const scene = p.scenes[i];
    onProgress("voice", i / p.scenes.length);
    try {
      const res = await fetch("/api/voice", {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ text: speechText(scene, p.children), lang: scene.lang }),
      });
      if (res.ok && res.headers.get("content-type")?.startsWith("audio/")) {
        assets.audio[scene.id] = URL.createObjectURL(await res.blob());
      }
    } catch {
      /* sin voz del servidor: voz del navegador */
    }
  }
  onProgress("voice", 1);

  // Avatar remoto: solo si hay proveedor real. Requiere subir el audio a una URL pública
  // (ver README); aquí se deja el punto de integración sin bloquear el flujo mock.
  onProgress("avatar", 1);

  onProgress("compose", 0);
  await new Promise((r) => setTimeout(r, 900));
  onProgress("compose", 1);
  return { assets, providers: render.providers };
}
