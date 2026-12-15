import type { AvatarProvider, AvatarStatus } from "./types";

export class MockAvatarProvider implements AvatarProvider {
  name = "mock";
  async createJob() {
    return { jobId: "mock-job" };
  }
  async getStatus() {
    return { status: "completed" as AvatarStatus };
  }
}

/**
 * Avatar con lip-sync en HeyGen. Necesita `audioUrl` pública (sube antes el audio de
 * ElevenLabs a tu almacenamiento: S3, Vercel Blob…). Sin probar contra la API real;
 * comprueba los campos con la documentación vigente de HeyGen antes de usarlo.
 */
export class HeyGenAvatarProvider implements AvatarProvider {
  name = "heygen";
  constructor(
    private apiKey: string,
    private avatarId: string,
  ) {}

  async createJob({ audioUrl, width, height }: { audioUrl: string; width: number; height: number }) {
    const res = await fetch("https://api.heygen.com/v2/video/generate", {
      method: "POST",
      headers: { "X-Api-Key": this.apiKey, "content-type": "application/json" },
      body: JSON.stringify({
        video_inputs: [
          {
            character: { type: "avatar", avatar_id: this.avatarId, avatar_style: "normal" },
            voice: { type: "audio", audio_url: audioUrl },
            background: { type: "color", value: "#00FF00" },
          },
        ],
        dimension: { width, height },
      }),
    });
    if (!res.ok) throw new Error(`HeyGen ${res.status}`);
    const data = (await res.json()) as { data?: { video_id?: string } };
    const jobId = data.data?.video_id;
    if (!jobId) throw new Error("HeyGen no devolvió video_id");
    return { jobId };
  }

  async getStatus(jobId: string) {
    const res = await fetch(`https://api.heygen.com/v1/video_status.get?video_id=${encodeURIComponent(jobId)}`, {
      headers: { "X-Api-Key": this.apiKey },
    });
    if (!res.ok) throw new Error(`HeyGen ${res.status}`);
    const d = ((await res.json()) as { data?: { status?: string; video_url?: string; error?: unknown } }).data ?? {};
    const status: AvatarStatus =
      d.status === "completed" ? "completed" : d.status === "failed" ? "failed" : d.status === "pending" ? "pending" : "processing";
    return { status, videoUrl: d.video_url, error: d.error ? String(d.error) : undefined };
  }
}
