import { NextResponse } from "next/server";
import { getVoiceProvider } from "@/lib/services/config";
import type { Lang } from "@/lib/types";

export const runtime = "nodejs";

/**
 * POST /api/voice { text, lang } — voz de Santa.
 * - Con proveedor real: responde el audio (audio/mpeg).
 * - Sin proveedor: responde JSON { mode: "browser" } y el cliente usa speechSynthesis.
 */
export async function POST(req: Request) {
  const { text, lang } = (await req.json().catch(() => ({}))) as { text?: string; lang?: Lang };
  if (!text || (lang !== "es" && lang !== "en") || text.length > 2500) {
    return NextResponse.json({ error: "Texto o idioma inválido" }, { status: 400 });
  }
  const provider = getVoiceProvider();
  try {
    const out = await provider.synthesize({ text, lang });
    if (out.kind === "browser") return NextResponse.json({ mode: "browser", provider: provider.name });
    return new NextResponse(out.audio, { headers: { "content-type": out.mime, "x-provider": provider.name } });
  } catch (err) {
    console.error("[voice]", err);
    // Degradación elegante: el cliente cae a la voz del navegador.
    return NextResponse.json({ mode: "browser", provider: provider.name, warning: "El proveedor de voz falló" });
  }
}
