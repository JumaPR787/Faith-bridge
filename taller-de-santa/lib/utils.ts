import type { Child, Lang, Project, Scene } from "./types";

export const uid = () => Math.random().toString(36).slice(2, 9);

export function joinList(items: string[], lang: Lang): string {
  const list = items.filter(Boolean);
  if (list.length <= 1) return list[0] ?? "";
  const and = lang === "es" ? "y" : "and";
  if (list.length === 2) return `${list[0]} ${and} ${list[1]}`;
  const head = list.slice(0, -1).join(", ");
  return lang === "es" ? `${head} y ${list.at(-1)}` : `${head}, and ${list.at(-1)}`;
}

export function childDisplayName(c: Child) {
  return c.name.trim() || "—";
}

/** Texto que se manda a la voz: sustituye cada nombre por su pronunciación. */
export function speechText(scene: Scene, children: Child[]): string {
  let t = scene.text;
  for (const c of children) {
    const name = c.name.trim();
    const ph = c.phonetic.trim();
    if (name && ph) t = t.split(name).join(ph);
  }
  return t;
}

export function estimateDuration(text: string): number {
  const words = text.trim().split(/\s+/).filter(Boolean).length;
  return Math.min(22, Math.max(4.5, words / 2.4 + 1.4));
}

/** Parte el texto en frases para los subtítulos. */
export function splitSentences(text: string): string[] {
  const parts = text.match(/[^.!?¡¿…]+[.!?…]*|[¡¿][^.!?]*[.!?]*/g) ?? [text];
  const out: string[] = [];
  for (const p of parts.map((s) => s.trim()).filter(Boolean)) {
    // Frases muy largas: partir por comas.
    if (p.length > 90) {
      const sub = p.split(/(?<=,)\s+/);
      let cur = "";
      for (const s of sub) {
        if ((cur + " " + s).length > 80 && cur) {
          out.push(cur.trim());
          cur = s;
        } else cur += " " + s;
      }
      if (cur.trim()) out.push(cur.trim());
    } else out.push(p);
  }
  return out.length ? out : [text];
}

/** Datos que determinan el guion (sin fotos, que no lo cambian). */
export function scriptFingerprint(p: Project): string {
  return JSON.stringify({
    c: p.children.map(({ photo: _photo, ...rest }) => rest),
    lm: p.languageMode,
    bo: p.bilingualOrder,
    t: p.tone,
    f: p.familyName,
    n: p.closingNote,
  });
}

export function languagesOf(p: Pick<Project, "languageMode" | "bilingualOrder">): {
  main: Lang;
  closing: Lang;
} {
  if (p.languageMode === "es") return { main: "es", closing: "es" };
  if (p.languageMode === "en") return { main: "en", closing: "en" };
  return p.bilingualOrder === "es-en"
    ? { main: "es", closing: "en" }
    : { main: "en", closing: "es" };
}
