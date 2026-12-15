import type { Child, Project, Tag } from "./types";
import { generateScenes } from "./script";
import { scriptFingerprint, uid } from "./utils";

export const INTEREST_OPTIONS: Tag[] = [
  { es: "videojuegos", en: "video games" },
  { es: "superhéroes", en: "superheroes" },
  { es: "animación", en: "animated movies" },
  { es: "deportes", en: "sports" },
  { es: "música", en: "music" },
  { es: "dinosaurios", en: "dinosaurs" },
  { es: "dibujar", en: "drawing" },
  { es: "animales", en: "animals" },
];

export const STRENGTH_OPTIONS: Tag[] = [
  { es: "matemáticas", en: "math" },
  { es: "lectura", en: "reading" },
  { es: "amabilidad", en: "kindness" },
  { es: "valentía", en: "bravery" },
  { es: "generosidad", en: "sharing" },
  { es: "ayudar en casa", en: "helping at home" },
  { es: "deportes", en: "sports" },
  { es: "creatividad", en: "creativity" },
];

export const CLUE_IDEAS = [
  "te llevará a un mundo de aventuras",
  "seguirá un camino colorido",
  "hace clic y se ilumina como una estrella",
  "tiene ruedas y mucha velocidad, ¡pero no es un coche!",
  "cabe en una mochila, pero guarda un universo entero",
  "con él, cada tarde será una gran historia",
];

/** Avatar infantil en SVG para el ejemplo (no usa fotos reales). */
function avatar(skin: string, hair: string, bg: [string, string], girl: boolean): string {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="400" height="480" viewBox="0 0 400 480">
<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${bg[0]}"/><stop offset="1" stop-color="${bg[1]}"/></linearGradient></defs>
<rect width="400" height="480" fill="url(#g)"/>
<ellipse cx="200" cy="500" rx="170" ry="130" fill="#b3242b"/>
<rect x="165" y="330" width="70" height="60" rx="20" fill="${skin}"/>
${girl ? `<path d="M85 250 Q70 120 200 110 Q330 120 315 250 L330 400 Q300 410 290 340 L110 340 Q100 410 70 400 Z" fill="${hair}"/>` : `<path d="M100 230 Q95 110 200 105 Q305 110 300 230 Z" fill="${hair}"/>`}
<ellipse cx="200" cy="250" rx="100" ry="115" fill="${skin}"/>
${girl ? `<path d="M100 235 Q130 130 200 125 Q275 130 300 235 Q250 180 200 190 Q150 180 100 235Z" fill="${hair}"/>` : `<path d="M102 220 Q120 130 200 125 Q285 130 298 220 Q270 165 200 170 Q130 165 102 220Z" fill="${hair}"/>`}
<ellipse cx="160" cy="255" rx="12" ry="16" fill="#2b1b14"/><ellipse cx="240" cy="255" rx="12" ry="16" fill="#2b1b14"/>
<circle cx="164" cy="249" r="4" fill="#fff"/><circle cx="244" cy="249" r="4" fill="#fff"/>
<circle cx="140" cy="295" r="18" fill="#ff8f8f" opacity=".45"/><circle cx="260" cy="295" r="18" fill="#ff8f8f" opacity=".45"/>
<path d="M165 300 Q200 340 235 300" stroke="#8a2b2b" stroke-width="7" fill="#fff" stroke-linecap="round"/>
<path d="M120 90 L200 20 L280 90 Z" fill="#b3242b"/><rect x="108" y="85" width="184" height="26" rx="13" fill="#fff"/><circle cx="200" cy="18" r="16" fill="#fff"/>
</svg>`;
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`;
}

function familyAvatar(): string {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="640" height="400" viewBox="0 0 640 400">
<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2b5d3a"/><stop offset="1" stop-color="#143222"/></linearGradient></defs>
<rect width="640" height="400" fill="url(#g)"/>
${[
  [140, "#e8b48c", "#5a3a22", 1.0, "#b3242b"],
  [320, "#f1c6a0", "#2b1b14", 1.15, "#1f5e3d"],
  [500, "#d9a07a", "#8a4b1f", 0.9, "#c9a227"],
]
  .map(
    ([x, skin, hair, s, shirt]) => `<g transform="translate(${x} 260) scale(${s})">
<ellipse cx="0" cy="150" rx="80" ry="90" fill="${shirt}"/>
<ellipse cx="0" cy="0" rx="62" ry="72" fill="${skin}"/>
<path d="M-66 -10 Q-60 -80 0 -82 Q60 -80 66 -10 Q40 -50 0 -48 Q-40 -50 -66 -10Z" fill="${hair}"/>
<ellipse cx="-22" cy="5" rx="7" ry="10" fill="#2b1b14"/><ellipse cx="22" cy="5" rx="7" ry="10" fill="#2b1b14"/>
<path d="M-22 35 Q0 55 22 35" stroke="#8a2b2b" stroke-width="5" fill="none" stroke-linecap="round"/></g>`,
  )
  .join("")}
</svg>`;
  return `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`;
}

export function emptyChild(): Child {
  return {
    id: uid(),
    name: "",
    phonetic: "",
    interests: [],
    strengths: [],
    occasion: { kind: "none", note: "" },
    giftClue: "",
  };
}

export function emptyProject(): Project {
  return {
    children: [emptyChild()],
    languageMode: "es",
    bilingualOrder: "es-en",
    tone: "warm",
    familyName: "",
    closingNote: "",
    scenes: [],
    scenesSource: "",
  };
}

export function sampleProject(): Project {
  const sofia: Child = {
    id: "sofia",
    name: "Sofía",
    phonetic: "",
    photo: avatar("#f1c6a0", "#5a3a22", ["#ffd9a8", "#f4a259"], true),
    interests: [INTEREST_OPTIONS[3], INTEREST_OPTIONS[5], INTEREST_OPTIONS[6]],
    strengths: [STRENGTH_OPTIONS[0], STRENGTH_OPTIONS[2]],
    occasion: { kind: "birthday", note: "" },
    giftClue: CLUE_IDEAS[0],
  };
  const mateo: Child = {
    id: "mateo",
    name: "Mateo",
    phonetic: "Ma-té-o",
    photo: avatar("#e8b48c", "#2b1b14", ["#b8e0f5", "#6fa8dc"], false),
    interests: [INTEREST_OPTIONS[0], INTEREST_OPTIONS[1]],
    strengths: [STRENGTH_OPTIONS[1], STRENGTH_OPTIONS[3]],
    occasion: { kind: "none", note: "" },
    giftClue: CLUE_IDEAS[1],
  };
  const base: Project = {
    children: [sofia, mateo],
    groupPhoto: familyAvatar(),
    languageMode: "es",
    bilingualOrder: "es-en",
    tone: "warm",
    familyName: "Familia Rivera",
    closingNote: "Mamá y papá los quieren con todo el corazón.",
    scenes: [],
    scenesSource: "",
  };
  base.scenes = generateScenes(base);
  base.scenesSource = scriptFingerprint(base);
  return base;
}
