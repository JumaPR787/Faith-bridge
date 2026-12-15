import { NextResponse } from "next/server";
import { getAvatarProvider } from "@/lib/services/config";

export const runtime = "nodejs";

/** POST /api/avatar { audioUrl } — crea un trabajo de avatar con lip-sync. */
export async function POST(req: Request) {
  const { audioUrl } = (await req.json().catch(() => ({}))) as { audioUrl?: string };
  const provider = getAvatarProvider();
  if (provider.name === "mock") return NextResponse.json({ mode: "builtin", provider: "mock" });
  if (!audioUrl || !/^https:\/\//.test(audioUrl)) {
    return NextResponse.json({ error: "audioUrl https pública requerida" }, { status: 400 });
  }
  try {
    const { jobId } = await provider.createJob({ audioUrl, width: 1280, height: 720 });
    return NextResponse.json({ mode: "remote", provider: provider.name, jobId });
  } catch (err) {
    console.error("[avatar]", err);
    return NextResponse.json({ mode: "builtin", provider: provider.name, warning: "El proveedor de avatar falló" });
  }
}

/** GET /api/avatar?jobId=… — estado del trabajo. */
export async function GET(req: Request) {
  const jobId = new URL(req.url).searchParams.get("jobId");
  if (!jobId) return NextResponse.json({ error: "jobId requerido" }, { status: 400 });
  try {
    return NextResponse.json(await getAvatarProvider().getStatus(jobId));
  } catch (err) {
    console.error("[avatar:status]", err);
    return NextResponse.json({ status: "failed", error: "Consulta fallida" });
  }
}
