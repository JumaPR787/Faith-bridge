import type { Project } from "../types";
import type { RenderManifest } from "./types";

/**
 * Manifiesto de composición: describe escenas, tarjetas de fotos, cajas de regalo y
 * subtítulos. En el mock lo consume el compositor de canvas del navegador. En
 * producción puede enviarse a un worker (Remotion / FFmpeg) que devuelva un MP4.
 */
export function buildManifest(p: Pick<Project, "children" | "scenes">): RenderManifest {
  return {
    version: 1,
    width: 1280,
    height: 720,
    fps: 30,
    children: p.children.map(({ id, name }) => ({ id, name })),
    scenes: p.scenes.map(({ id, kind, lang, label, text, childId }) => ({ id, kind, lang, label, text, childId })),
  };
}
