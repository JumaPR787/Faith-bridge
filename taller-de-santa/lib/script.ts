import type { Child, Lang, Project, Scene, Tone } from "./types";
import { joinList, languagesOf } from "./utils";

/** Generador de guion por plantillas. Es el "mock" de la IA y también el esqueleto
 *  (ids, rótulos, orden) sobre el que un LLM reescribe el texto en producción. */

const NUM_WORDS: Record<Lang, string[]> = {
  es: ["", "Un", "Dos", "Tres", "Cuatro", "Cinco"],
  en: ["", "A", "Two", "Three", "Four", "Five"],
};

export function cluesLabel(n: number, lang: Lang): string {
  if (lang === "es") return n === 1 ? "Un secreto navideño" : `${NUM_WORDS.es[n] ?? n} secretos navideños`;
  return n === 1 ? "A Christmas secret" : `${NUM_WORDS.en[n] ?? n} Christmas secrets`;
}

const LABELS = {
  es: { greeting: "Un mensaje de Navidad", child: "Una tarjeta de Navidad", closing: "Con cariño desde el Polo Norte" },
  en: { greeting: "A Christmas message", child: "A Christmas card", closing: "With love from the North Pole" },
};

interface ToneStrings {
  opener: (names: string) => string;
  welcome: string;
  cardIntro: (name: string) => string;
  interests: (list: string) => string;
  strengths: (list: string) => string;
  birthday: string;
  occasion: (note: string) => string;
  clueIntro: (name: string) => string;
  clueMid: string;
  clueOutro: string;
  closingKids: (names: string) => string;
  closingFamily: string;
  sign: string;
}

const T: Record<Lang, Record<Tone, ToneStrings>> = {
  es: {
    warm: {
      opener: (n) => `¡Jo, jo, jo! Hola, ${n}. Soy yo, Santa Claus, y les escribo desde mi taller en el Polo Norte.`,
      welcome: "Los elfos están trabajando a toda máquina y quería saludarlos personalmente antes de salir de viaje.",
      cardIntro: (n) => `${n}, tengo tu tarjeta aquí, en mi lugar favorito del taller.`,
      interests: (l) => `Mis elfos me contaron que te apasionan cosas como ${l}.`,
      strengths: (l) => `Y qué orgulloso estoy de ti: este año destacaste en ${l}.`,
      birthday: "¡Y ya casi llega tu cumpleaños! Prepárate para celebrar por partida doble.",
      occasion: (note) => `Tampoco se me escapa algo muy especial: ${note}.`,
      clueIntro: (n) => `${n}, acércate, que tengo un secreto navideño solo para ti.`,
      clueMid: "Esta es mi pista",
      clueOutro: "Shhh, no se lo cuentes a nadie. ¡Que siga siendo una sorpresa!",
      closingKids: (n) => `${n}, sigan siendo tan buenos, cuídense mucho y recuerden que lo mejor de la Navidad es estar juntos.`,
      closingFamily: "Y gracias a su familia, el mejor equipo que un Santa podría pedir.",
      sign: "¡Jo, jo, jo! ¡Feliz Navidad!",
    },
    playful: {
      opener: (n) => `¡JO, JO, JO! ¡Hola, ${n}! ¿Adivinan quién ganó el premio al abuelo más barbudo del Polo Norte? ¡Yo!`,
      welcome: "Los elfos me tienen mareado de tanto envolver, pero no podía irme sin saludarlos.",
      cardIntro: (n) => `¡${n}! ¡Mi lista dice que alguien muy especial se asoma por aquí!`,
      interests: (l) => `Un duende chismoso me susurró que te encantan ${l}. ¡Y no se equivocó!`,
      strengths: (l) => `Además mi lista de logros brilla con tu nombre: ${l}. ¡Choca esos guantes!`,
      birthday: "¡Y hay pastel a la vista! Tu cumpleaños se acerca y mis renos ya ensayan la canción.",
      occasion: (note) => `Y atención, que esto no se me pasa: ${note}.`,
      clueIntro: (n) => `${n}, ven, ven, ven. ¡Voy a soltar un secreto, pero solo uno!`,
      clueMid: "Aquí va la pista",
      clueOutro: "¡Palabra de elfo! Si lo cuentas, a Rodolfo se le apaga la nariz.",
      closingKids: (n) => `${n}, no se olviden de portarse bien, de comer galletas con mesura y de abrazar fuerte a los suyos.`,
      closingFamily: "¡Un abrazo enorme a toda su familia! Dejen leche tibia, que los renos tienen sed.",
      sign: "¡Jo, jo, jo! ¡Feliz Navidad!",
    },
    magical: {
      opener: (n) => `Jo, jo, jo… Saludos, ${n}. Soy Santa Claus, y les hablo desde el corazón del Polo Norte, donde la nieve brilla como estrellas.`,
      welcome: "Esta noche la magia está en el aire y mis renos esperan, inquietos, bajo las luces del norte.",
      cardIntro: (n) => `${n}, tu nombre está escrito con letras doradas en mi libro de la Navidad.`,
      interests: (l) => `El viento del norte me trajo un susurro: tu corazón late por ${l}.`,
      strengths: (l) => `Y el libro dorado también cuenta cuánto brillaste en ${l}. Eso es pura magia.`,
      birthday: "Y cuando la nieve aún no se derrita, llegará tu cumpleaños, otra noche de estrellas.",
      occasion: (note) => `El libro guarda también un momento muy especial: ${note}.`,
      clueIntro: (n) => `${n}, acércate y escucha en voz baja: la Navidad guarda un secreto para ti.`,
      clueMid: "Esto dicen las estrellas",
      clueOutro: "Guárdalo en tu corazón y la magia hará el resto.",
      closingKids: (n) => `${n}, lleven siempre la luz de la Navidad dentro de ustedes y compártanla con todos.`,
      closingFamily: "Gracias a quienes cuidan de ustedes cada día: ellos son la verdadera magia.",
      sign: "Jo, jo, jo… ¡Feliz Navidad!",
    },
  },
  en: {
    warm: {
      opener: (n) => `Ho, ho, ho! Hello, ${n}. It's me, Santa Claus, writing to you from my workshop at the North Pole.`,
      welcome: "The elves are working at full speed, and I wanted to say hello in person before I set off.",
      cardIntro: (n) => `${n}, I have your card right here, in my favorite spot in the workshop.`,
      interests: (l) => `My elves tell me you love things like ${l}.`,
      strengths: (l) => `And I'm so proud of you: this year you really shone at ${l}.`,
      birthday: "And your birthday is almost here! Get ready to celebrate twice.",
      occasion: (note) => `And something very special hasn't escaped me: ${note}.`,
      clueIntro: (n) => `${n}, come closer. I have a Christmas secret just for you.`,
      clueMid: "Here is my clue",
      clueOutro: "Shhh, don't tell anyone. Let it stay a surprise!",
      closingKids: (n) => `${n}, keep being so wonderful, take good care of each other, and remember the best part of Christmas is being together.`,
      closingFamily: "And thank you to your family, the best team a Santa could ask for.",
      sign: "Ho, ho, ho! Merry Christmas!",
    },
    playful: {
      opener: (n) => `HO, HO, HO! Hey there, ${n}! Guess who just won the Beardiest Grandpa of the North Pole award? Me!`,
      welcome: "The elves have me dizzy from all the wrapping, but I couldn't leave without saying hi.",
      cardIntro: (n) => `${n}! My list says someone very special is peeking in here!`,
      interests: (l) => `A gossipy elf whispered that you love ${l}. And he was right!`,
      strengths: (l) => `My achievements list is sparkling with your name: ${l}. High mitten!`,
      birthday: "And there's cake on the horizon! Your birthday is coming and the reindeer are already rehearsing the song.",
      occasion: (note) => `And pay attention, because I never miss this: ${note}.`,
      clueIntro: (n) => `${n}, come here, come here! I'm about to spill a secret, but only one!`,
      clueMid: "Here comes the clue",
      clueOutro: "Elf's honor! If you tell, Rudolph's nose goes dark.",
      closingKids: (n) => `${n}, remember to be good, to go easy on the cookies, and to hug your loved ones tight.`,
      closingFamily: "A giant hug to your whole family! Leave some warm milk, the reindeer are thirsty.",
      sign: "Ho, ho, ho! Merry Christmas!",
    },
    magical: {
      opener: (n) => `Ho, ho, ho… Greetings, ${n}. I am Santa Claus, speaking to you from the heart of the North Pole, where the snow glimmers like stars.`,
      welcome: "Tonight there is magic in the air, and my reindeer wait restlessly beneath the northern lights.",
      cardIntro: (n) => `${n}, your name is written in golden letters in my Christmas book.`,
      interests: (l) => `The north wind brought me a whisper: your heart beats for ${l}.`,
      strengths: (l) => `And the golden book also tells how brightly you shone at ${l}. That is pure magic.`,
      birthday: "And before the snow melts, your birthday will arrive, another night of stars.",
      occasion: (note) => `The book also keeps a very special moment: ${note}.`,
      clueIntro: (n) => `${n}, come closer and listen softly: Christmas keeps a secret for you.`,
      clueMid: "This is what the stars say",
      clueOutro: "Keep it in your heart and the magic will do the rest.",
      closingKids: (n) => `${n}, always carry the light of Christmas within you and share it with everyone.`,
      closingFamily: "Thank you to those who care for you every day: they are the true magic.",
      sign: "Ho, ho, ho… Merry Christmas!",
    },
  },
};

export const FALLBACK_CLUE: Record<Lang, string> = {
  es: "es algo que te hará sonreír de oreja a oreja",
  en: "it is something that will make you smile from ear to ear",
};

function namesOf(children: Child[], lang: Lang) {
  return joinList(children.map((c) => c.name.trim() || "…"), lang);
}

function childText(c: Child, lang: Lang, tone: Tone): string {
  const t = T[lang][tone];
  const parts = [t.cardIntro(c.name.trim())];
  const interests = c.interests.map((i) => i[lang]);
  const strengths = c.strengths.map((i) => i[lang]);
  if (interests.length) parts.push(t.interests(joinList(interests, lang)));
  if (strengths.length) parts.push(t.strengths(joinList(strengths, lang)));
  if (c.occasion.kind === "birthday") parts.push(t.birthday);
  else if (c.occasion.kind === "other" && c.occasion.note.trim()) parts.push(t.occasion(c.occasion.note.trim().replace(/[.!]+$/, "")));
  return parts.join(" ");
}

function clueText(c: Child, lang: Lang, tone: Tone): string {
  const t = T[lang][tone];
  const clue = c.giftClue.trim().replace(/[.!]+$/, "") || FALLBACK_CLUE[lang];
  return `${t.clueIntro(c.name.trim())} ${t.clueMid}: ${clue}. ${t.clueOutro}`;
}

export function generateScenes(
  p: Pick<Project, "children" | "languageMode" | "bilingualOrder" | "tone" | "familyName" | "closingNote">,
): Scene[] {
  const { main, closing } = languagesOf(p);
  const tone = p.tone;
  const scenes: Scene[] = [];
  const tMain = T[main][tone];

  scenes.push({
    id: "greeting",
    kind: "greeting",
    lang: main,
    label: LABELS[main].greeting,
    text: `${tMain.opener(namesOf(p.children, main))} ${tMain.welcome}`,
  });
  for (const c of p.children) {
    scenes.push({ id: `child-${c.id}`, kind: "child", childId: c.id, lang: main, label: LABELS[main].child, text: childText(c, main, tone) });
  }
  for (const c of p.children) {
    scenes.push({
      id: `clue-${c.id}`,
      kind: "clue",
      childId: c.id,
      lang: main,
      label: cluesLabel(p.children.length, main),
      text: clueText(c, main, tone),
    });
  }
  const tc = T[closing][tone];
  const closingParts = [tc.closingKids(namesOf(p.children, closing)), tc.closingFamily];
  if (p.closingNote.trim()) closingParts.push(p.closingNote.trim());
  closingParts.push(tc.sign);
  scenes.push({ id: "closing", kind: "closing", lang: closing, label: LABELS[closing].closing, text: closingParts.join(" ") });
  return scenes;
}
