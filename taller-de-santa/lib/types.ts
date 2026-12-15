export type Lang = "es" | "en";
export type LanguageMode = "es" | "en" | "bilingual";
export type BilingualOrder = "es-en" | "en-es";
export type Tone = "warm" | "playful" | "magical";
export type SceneKind = "greeting" | "child" | "clue" | "closing";

/** Etiqueta con traducción, para que el guion salga en el idioma elegido. */
export interface Tag {
  es: string;
  en: string;
}

export interface Occasion {
  kind: "none" | "birthday" | "other";
  note: string;
}

export interface Child {
  id: string;
  name: string;
  /** Cómo debe pronunciarlo Santa (solo para la voz). */
  phonetic: string;
  /** Data URL (JPEG redimensionado). */
  photo?: string;
  interests: Tag[];
  strengths: Tag[];
  occasion: Occasion;
  giftClue: string;
}

export interface Scene {
  id: string;
  kind: SceneKind;
  childId?: string;
  lang: Lang;
  /** Rótulo mágico en serif que aparece arriba. */
  label: string;
  /** Lo que dice Santa (también son los subtítulos). */
  text: string;
}

export interface Project {
  children: Child[];
  groupPhoto?: string;
  languageMode: LanguageMode;
  bilingualOrder: BilingualOrder;
  tone: Tone;
  familyName: string;
  closingNote: string;
  scenes: Scene[];
  /** Huella de los datos con que se generó `scenes`. */
  scenesSource: string;
}

/** Recursos preparados por el pipeline antes de reproducir. */
export interface VideoAssets {
  /** URL de audio por escena (si hay voz real). Sin entrada => voz del navegador. */
  audio: Record<string, string>;
}
