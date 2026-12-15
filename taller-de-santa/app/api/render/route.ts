import { NextResponse } from "next/server";
import { buildManifest } from "@/lib/services/render";
import { providerSummary } from "@/lib/services/config";
import type { Project } from "@/lib/types";

export const runtime = "nodejs";

/**
 * POST /api/render { children, scenes } — devuelve el manifiesto de composición y los
 * proveedores activos. Hoy la composición se hace en el navegador (canvas).
 * Punto de enganche de producción: encolar aquí un worker (Remotion/FFmpeg) que
 * combine fotos, audio y clips de avatar y devuelva la URL del MP4.
 */
export async function POST(req: Request) {
  const body = (await req.json().catch(() => null)) as Pick<Project, "children" | "scenes"> | null;
  if (!body || !Array.isArray(body.scenes) || !body.scenes.length || !Array.isArray(body.children)) {
    return NextResponse.json({ error: "Proyecto inválido" }, { status: 400 });
  }
  return NextResponse.json({ mode: "client", providers: providerSummary(), manifest: buildManifest(body) });
}
