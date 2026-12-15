import { NextResponse } from "next/server";
import { getScriptProvider } from "@/lib/services/config";
import type { ScriptInput } from "@/lib/services/types";

export const runtime = "nodejs";

/** POST /api/script — genera el guion (escenas) para los niños indicados. */
export async function POST(req: Request) {
  let body: ScriptInput;
  try {
    body = (await req.json()) as ScriptInput;
  } catch {
    return NextResponse.json({ error: "JSON inválido" }, { status: 400 });
  }
  if (!Array.isArray(body.children) || body.children.length === 0 || body.children.length > 6) {
    return NextResponse.json({ error: "Indica entre 1 y 6 niños" }, { status: 400 });
  }
  // Las fotos nunca viajan al proveedor de guion.
  const children = body.children.map((c) => ({ ...c, photo: undefined }));
  const provider = getScriptProvider();
  const scenes = await provider.generate({ ...body, children });
  return NextResponse.json({ provider: provider.name, scenes });
}
