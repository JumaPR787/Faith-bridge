"use client";

import Link from "next/link";
import { Header } from "@/components/Header";
import { VideoPlayer } from "@/components/VideoPlayer";
import { useProject } from "@/lib/store";

export default function ResultPage() {
  const { project, assets, ready } = useProject();
  const hasVideo = project.scenes.length > 0 && project.children.every((c) => c.name.trim());
  const names = project.children.map((c) => c.name).join(" y ");

  return (
    <>
      <Header
        right={
          <Link href="/crear" className="btn btn-ghost !px-4 !py-2 text-sm">
            ✎ Editar guion
          </Link>
        }
      />
      <main className="mx-auto max-w-5xl px-5 pb-20">
        {!ready ? (
          <p className="py-20 text-center">Abriendo el taller…</p>
        ) : hasVideo ? (
          <>
            <h1 className="mb-6 text-center text-3xl font-bold text-gold-light md:text-4xl">El mensaje de Santa para {names}</h1>
            <VideoPlayer project={project} assets={assets} />
          </>
        ) : (
          <div className="paper mx-auto mt-10 max-w-lg p-8 text-center">
            <h1 className="text-2xl font-bold">Aún no hay un video</h1>
            <p className="mt-2 text-[#5a3a22]">Crea uno nuevo; en pocos minutos estará listo.</p>
            <Link href="/crear" className="btn btn-gold mt-6">Crear el video de Santa</Link>
          </div>
        )}
      </main>
    </>
  );
}
