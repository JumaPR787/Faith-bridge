import { Header } from "@/components/Header";
import { SantaIllustration } from "@/components/SantaIllustration";
import { StartButtons } from "@/components/StartButtons";

const STEPS = [
  { n: "1", title: "¿Para quién es?", text: "Un niño o varios hermanos en el mismo video, cada uno con su propio bloque." },
  { n: "2", title: "Foto, gustos y un secreto", text: "Sube su foto, cuéntanos qué le encanta y escribe una pista enigmática del regalo." },
  { n: "3", title: "Idioma y tono de Santa", text: "Español, inglés o mezcla bilingüe, con un Santa cariñoso, divertido o mágico." },
  { n: "4", title: "Revisa el guion", text: "Edita cada escena antes de que los elfos preparen el video." },
];

const SCENES = [
  ["Un mensaje de Navidad", "Santa saluda desde el taller del Polo Norte"],
  ["Una tarjeta para cada niño", "Foto en marco dorado, gustos y logros"],
  ["Dos secretos navideños", "Pistas de regalos sin arruinar la sorpresa"],
  ["Feliz Navidad", "Mensaje final y foto familiar"],
];

export default function Home() {
  return (
    <>
      <Header />
      <main>
        <section className="mx-auto grid max-w-6xl items-center gap-10 px-5 pb-16 pt-6 md:grid-cols-[1.1fr_.9fr]">
          <div>
            <p className="mb-4 text-sm font-semibold uppercase tracking-[.3em] text-gold">Desde el Polo Norte</p>
            <h1 className="text-5xl font-bold leading-[1.05] text-cream md:text-7xl">
              Santa le habla <em className="text-gold-light">a tus hijos</em>, por su nombre
            </h1>
            <p className="mt-6 max-w-xl text-lg leading-relaxed text-cream/80">
              Crea en pocos minutos un video navideño personalizado: sus fotos en marcos dorados, sus gustos y logros, una pista
              secreta de su regalo y un cierre en familia.
            </p>
            <div className="mt-8">
              <StartButtons />
            </div>
            <p className="mt-5 text-sm text-cream/55">Modo demostración: funciona sin cuentas ni claves. Tus fotos no salen de tu navegador.</p>
          </div>
          <div className="relative mx-auto w-full max-w-md">
            <div className="absolute inset-0 -z-10 rounded-full bg-gold/10 blur-3xl" />
            <div className="gold-frame rotate-[-2deg]">
              <div className="mat">
                <div className="grid aspect-[4/5] place-items-center overflow-hidden bg-gradient-to-b from-[#47291a] to-[#1c0f08]">
                  <SantaIllustration className="w-4/5" talk />
                </div>
              </div>
            </div>
            <p className="font-magic mt-6 text-center text-2xl italic text-gold-light">“¡Jo, jo, jo! Hola, Sofía…”</p>
          </div>
        </section>

        <section className="mx-auto max-w-6xl px-5 pb-16">
          <h2 className="mb-8 text-center text-3xl font-bold text-gold-light">Cómo funciona</h2>
          <ol className="grid gap-5 md:grid-cols-4">
            {STEPS.map((s) => (
              <li key={s.n} className="paper p-5">
                <span className="font-magic text-5xl font-bold text-cranberry/30">{s.n}</span>
                <h3 className="mt-1 text-lg font-bold">{s.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-[#5a3a22]">{s.text}</p>
              </li>
            ))}
          </ol>
        </section>

        <section className="mx-auto max-w-6xl px-5 pb-20">
          <h2 className="mb-8 text-center text-3xl font-bold text-gold-light">Así se ve el video</h2>
          <div className="grid gap-4 md:grid-cols-4">
            {SCENES.map(([t, d], i) => (
              <div key={t} className="rounded-2xl border border-gold/40 bg-black/25 p-5">
                <p className="text-xs font-semibold uppercase tracking-[.25em] text-gold">Escena {i + 1}</p>
                <p className="font-magic mt-2 text-xl font-bold italic text-cream">{t}</p>
                <p className="mt-1 text-sm text-cream/70">{d}</p>
              </div>
            ))}
          </div>
        </section>
      </main>
      <footer className="border-t border-gold/20 px-5 py-8 text-center text-sm text-cream/50">
        Taller de Santa · Hecho con cariño para la Navidad
      </footer>
    </>
  );
}
