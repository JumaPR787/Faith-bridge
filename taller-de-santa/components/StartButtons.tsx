"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { sampleProject } from "@/lib/samples";
import { useProject } from "@/lib/store";

export function StartButtons() {
  const router = useRouter();
  const { replace, reset } = useProject();
  return (
    <div className="flex flex-wrap items-center gap-4">
      <Link href="/crear" onClick={() => reset()} className="btn btn-gold text-lg">
        Crear el video de Santa
      </Link>
      <button
        className="btn btn-ghost"
        onClick={() => {
          replace(sampleProject());
          router.push("/resultado");
        }}
      >
        Ver un ejemplo
      </button>
    </div>
  );
}
