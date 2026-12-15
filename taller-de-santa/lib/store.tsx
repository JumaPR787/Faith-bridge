"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { emptyProject } from "./samples";
import type { Project, VideoAssets } from "./types";

const KEY = "taller-de-santa:v1";

interface Store {
  project: Project;
  ready: boolean;
  /** Recursos de voz del servidor (no persisten al recargar). */
  assets: VideoAssets;
  update: (patch: Partial<Project> | ((p: Project) => Project)) => void;
  replace: (p: Project) => void;
  setAssets: (a: VideoAssets) => void;
  reset: () => void;
}

const Ctx = createContext<Store | null>(null);

export function ProjectProvider({ children }: { children: ReactNode }) {
  const [project, setProject] = useState<Project>(emptyProject);
  const [assets, setAssets] = useState<VideoAssets>({ audio: {} });
  const [ready, setReady] = useState(false);
  const loaded = useRef(false);

  useEffect(() => {
    try {
      const raw = sessionStorage.getItem(KEY);
      if (raw) setProject({ ...emptyProject(), ...(JSON.parse(raw) as Project) });
    } catch {
      /* almacenamiento no disponible */
    }
    loaded.current = true;
    setReady(true);
  }, []);

  useEffect(() => {
    if (!loaded.current) return;
    const id = setTimeout(() => {
      try {
        sessionStorage.setItem(KEY, JSON.stringify(project));
      } catch {
        /* cuota excedida: seguimos solo en memoria */
      }
    }, 300);
    return () => clearTimeout(id);
  }, [project]);

  const update = useCallback((patch: Partial<Project> | ((p: Project) => Project)) => {
    setProject((p) => (typeof patch === "function" ? patch(p) : { ...p, ...patch }));
  }, []);
  const replace = useCallback((p: Project) => setProject(p), []);
  const reset = useCallback(() => {
    setProject(emptyProject());
    setAssets({ audio: {} });
    try {
      sessionStorage.removeItem(KEY);
    } catch {}
  }, []);

  const value = useMemo(() => ({ project, ready, assets, update, replace, setAssets, reset }), [project, ready, assets, update, replace, reset]);
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useProject() {
  const v = useContext(Ctx);
  if (!v) throw new Error("useProject fuera de ProjectProvider");
  return v;
}
