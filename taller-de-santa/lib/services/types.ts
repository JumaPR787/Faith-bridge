import type { Child, Lang, Project, Scene } from "../types";

export type ScriptInput = Pick<
  Project,
  "children" | "languageMode" | "bilingualOrder" | "tone" | "familyName" | "closingNote"
>;

export interface ScriptProvider {
  name: string;
  generate(input: ScriptInput): Promise<Scene[]>;
}

export type VoiceResult =
  | { kind: "audio"; audio: ArrayBuffer; mime: string }
  /** Sin proveedor: el cliente usa la voz del navegador (speechSynthesis). */
  | { kind: "browser" };

export interface VoiceProvider {
  name: string;
  synthesize(req: { text: string; lang: Lang }): Promise<VoiceResult>;
}

export type AvatarStatus = "pending" | "processing" | "completed" | "failed";

export interface AvatarProvider {
  name: string;
  /** Crea un clip de Santa hablando con lip-sync a partir de un audio público. */
  createJob(req: { audioUrl: string; width: number; height: number }): Promise<{ jobId: string }>;
  getStatus(jobId: string): Promise<{ status: AvatarStatus; videoUrl?: string; error?: string }>;
}

export interface RenderManifestScene {
  id: string;
  kind: Scene["kind"];
  lang: Lang;
  label: string;
  text: string;
  childId?: string;
}

export interface RenderManifest {
  version: 1;
  width: number;
  height: number;
  fps: number;
  children: Pick<Child, "id" | "name">[];
  scenes: RenderManifestScene[];
}
