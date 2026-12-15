import { generateScenes } from "../script";
import type { Scene } from "../types";
import type { ScriptInput, ScriptProvider } from "./types";

export class MockScriptProvider implements ScriptProvider {
  name = "mock";
  async generate(input: ScriptInput): Promise<Scene[]> {
    return generateScenes(input);
  }
}

/**
 * Guion con IA. Parte del esqueleto de plantillas (ids, orden, rótulos) y pide al
 * modelo reescribir el texto de cada escena. Si falla algo, devuelve las plantillas.
 * Nota: este adaptador no se ha probado contra la API real (la sesión no tenía clave).
 */
export class AnthropicScriptProvider implements ScriptProvider {
  name = "anthropic";
  constructor(
    private apiKey: string,
    private model: string,
  ) {}

  async generate(input: ScriptInput): Promise<Scene[]> {
    const skeleton = generateScenes(input);
    try {
      const facts = input.children.map((c) => ({
        id: c.id,
        name: c.name,
        interests: c.interests.map((i) => i.es),
        strengths: c.strengths.map((i) => i.es),
        occasion: c.occasion,
        giftClue: c.giftClue,
      }));
      const system =
        "Eres Santa Claus escribiendo el guion hablado de un video navideño para niños. " +
        "Reescribe el texto de cada escena con calidez y fantasía, sin arruinar la sorpresa de los regalos: " +
        "usa la pista del regalo tal cual como pista enigmática, sin nombrar el objeto. " +
        "Conserva el idioma de cada escena (campo lang), los nombres exactos de los niños y entre 25 y 70 palabras por escena. " +
        'Responde SOLO con un objeto JSON {"<id de escena>": "<texto>"} con todos los ids recibidos.';
      const user = JSON.stringify({
        tone: input.tone,
        familyName: input.familyName,
        closingNote: input.closingNote,
        children: facts,
        scenes: skeleton.map(({ id, kind, lang, childId, text }) => ({ id, kind, lang, childId, draft: text })),
      });
      const res = await fetch("https://api.anthropic.com/v1/messages", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-api-key": this.apiKey,
          "anthropic-version": "2023-06-01",
        },
        body: JSON.stringify({
          model: this.model,
          max_tokens: 2000,
          system,
          messages: [{ role: "user", content: user }],
        }),
      });
      if (!res.ok) throw new Error(`Anthropic ${res.status}`);
      const data = (await res.json()) as { content?: { type: string; text?: string }[] };
      const raw = data.content?.find((b) => b.type === "text")?.text ?? "";
      const json = JSON.parse(raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1)) as Record<string, string>;
      return skeleton.map((s) => ({ ...s, text: typeof json[s.id] === "string" && json[s.id].trim() ? json[s.id].trim() : s.text }));
    } catch (err) {
      console.error("[script] IA no disponible, uso plantillas:", err);
      return skeleton;
    }
  }
}
