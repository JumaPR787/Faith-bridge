import Link from "next/link";

export function Header({ right }: { right?: React.ReactNode }) {
  return (
    <header className="mx-auto flex max-w-6xl items-center justify-between px-5 py-5">
      <Link href="/" className="group flex items-center gap-3">
        <span className="grid size-10 place-items-center rounded-full bg-gradient-to-b from-gold-light to-gold-dark text-xl shadow-lg ring-2 ring-gold/60" aria-hidden>
          🎅
        </span>
        <span className="font-magic text-2xl font-bold tracking-wide text-gold-light group-hover:text-white">Taller de Santa</span>
      </Link>
      {right}
    </header>
  );
}
