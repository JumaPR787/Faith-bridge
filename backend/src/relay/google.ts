import type { FastifyBaseLogger } from "fastify";
import WebSocket from "ws";
import type { Config } from "../config.js";
import type { MeterStop, UsageMeter } from "./meter.js";
import { CLOSE_BUDGET, CLOSE_QUOTA, CLOSE_UPSTREAM, sendError } from "./relay.js";

/** Respuesta de StreamingRecognize (v2), con solo los campos que se usan. */
export interface GoogleStreamingResponse {
  results?: Array<{
    alternatives?: Array<{ transcript?: string | null }> | null;
    isFinal?: boolean | null;
    stability?: number | null;
    resultEndOffset?: { seconds?: number | string | { toNumber(): number } | null; nanos?: number | null } | null;
    languageCode?: string | null;
  }> | null;
}

export interface GoogleStream {
  write(request: object): boolean;
  end(): void;
  on(event: "data", cb: (r: GoogleStreamingResponse) => void): this;
  on(event: "error", cb: (e: Error) => void): this;
  on(event: "end", cb: () => void): this;
  removeAllListeners(): this;
  destroy?(): void;
}

export type GoogleStreamFactory = () => GoogleStream;

/** Cliente real de Google Cloud Speech-to-Text v2 (gRPC). */
export async function createGoogleStreamFactory(cfg: Config): Promise<GoogleStreamFactory> {
  const { v2 } = await import("@google-cloud/speech");
  const credentials = cfg.GOOGLE_CREDENTIALS_JSON ? (JSON.parse(cfg.GOOGLE_CREDENTIALS_JSON) as Record<string, unknown>) : undefined;
  const client = new v2.SpeechClient({
    projectId: cfg.GOOGLE_CLOUD_PROJECT,
    ...(credentials ? { credentials } : {}),
    ...(cfg.GOOGLE_CLOUD_LOCATION !== "global" ? { apiEndpoint: `${cfg.GOOGLE_CLOUD_LOCATION}-speech.googleapis.com` } : {}),
  });
  return () => client._streamingRecognize() as unknown as GoogleStream;
}

const LANG_RE = /^[a-z]{2,3}(-[A-Za-z0-9]{2,8}){0,3}$/;
/** Google corta cada stream a los 5 minutos de audio: se rota antes. */
const MAX_STREAM_SECONDS = 270;
const SAMPLE_RATE = 16_000;

function offsetMs(o: NonNullable<NonNullable<GoogleStreamingResponse["results"]>[number]["resultEndOffset"]>): number {
  const s = o.seconds;
  const seconds = typeof s === "number" ? s : typeof s === "string" ? Number(s) : s ? s.toNumber() : 0;
  return Math.round(seconds * 1000 + (o.nanos ?? 0) / 1e6);
}

/**
 * Protocolo simple entre la app y el servidor para Google (que no tiene WebSocket):
 * - app → servidor: audio PCM16 16 kHz en binario; {"type":"finalize"}; {"type":"close"}.
 * - servidor → app: {"type":"ready"}; {"type":"result", text, isFinal, stability, language, endMs};
 *   {"type":"fb_error", code}.
 * "finalize" cierra la frase: Google entrega el resultado final y la siguiente frase abre
 * un stream nuevo. endMs es acumulado desde el inicio de la conexión.
 */
export function relayGoogle(
  client: WebSocket,
  cfg: Config,
  factory: GoogleStreamFactory,
  query: Record<string, unknown>,
  meter: UsageMeter,
  log: FastifyBaseLogger,
  onEnd: () => void,
): { stop: (reason: MeterStop) => void } {
  const languages = String(query.language ?? "")
    .split(",")
    .map((l) => l.trim())
    .filter((l) => LANG_RE.test(l))
    .slice(0, 3);
  const model = typeof query.model === "string" && /^[a-z0-9_]{2,30}$/.test(query.model) ? query.model : cfg.GOOGLE_STT_MODEL;
  const recognizer = `projects/${cfg.GOOGLE_CLOUD_PROJECT ?? "-"}/locations/${cfg.GOOGLE_CLOUD_LOCATION}/recognizers/_`;

  let stream: GoogleStream | null = null;
  let streamSeconds = 0;
  let baseMs = 0;
  let lastEndMs = 0;
  let ended = false;

  const send = (msg: object) => {
    if (client.readyState === WebSocket.OPEN) client.send(JSON.stringify(msg));
  };

  const closeStream = () => {
    if (!stream) return;
    stream.end();
    stream = null;
    baseMs += streamSeconds * 1000;
    streamSeconds = 0;
  };

  const openStream = (): GoogleStream => {
    const s = factory();
    const streamBase = baseMs;
    s.on("data", (r) => {
      // Google puede partir un resultado en varios trozos (estable + inestable): se envían unidos.
      const results = r.results ?? [];
      let maxEnd = 0;
      for (const result of results) {
        if (result.resultEndOffset) maxEnd = Math.max(maxEnd, offsetMs(result.resultEndOffset));
      }
      const endMs = streamBase + maxEnd;
      lastEndMs = Math.max(lastEndMs, endMs);
      const language = results.find((x) => x.languageCode)?.languageCode ?? languages[0] ?? null;
      const join = (list: typeof results) => list.map((x) => (x.alternatives?.[0]?.transcript ?? "").trim()).filter(Boolean).join(" ");
      const finals = results.filter((x) => x.isFinal === true);
      const interims = results.filter((x) => x.isFinal !== true);
      if (finals.length) send({ type: "result", text: join(finals), isFinal: true, stability: 1, language, endMs });
      if (interims.length) {
        send({ type: "result", text: join(interims), isFinal: false, stability: interims[0]?.stability ?? 0, language, endMs });
      }
    });
    s.on("error", (err) => {
      log.warn({ provider: "google", err: err.message.slice(0, 160) }, "google stream error");
      sendError(client, "upstream_error");
      if (stream === s) stream = null;
    });
    s.on("end", () => {
      if (stream === s) stream = null;
    });
    s.write({
      recognizer,
      streamingConfig: {
        config: {
          explicitDecodingConfig: { encoding: "LINEAR16", sampleRateHertz: SAMPLE_RATE, audioChannelCount: 1 },
          languageCodes: languages.length ? languages : ["en-US"],
          model,
          features: { enableAutomaticPunctuation: true },
        },
        streamingFeatures: { interimResults: true },
      },
    });
    return s;
  };

  const finish = () => {
    if (ended) return;
    ended = true;
    closeStream();
    void meter.close().finally(onEnd);
  };

  const stop = (reason: MeterStop) => {
    sendError(client, reason);
    closeStream();
    client.close(reason === "quota_exhausted" ? CLOSE_QUOTA : CLOSE_BUDGET, reason);
  };

  client.on("message", (data, isBinary) => {
    if (isBinary) {
      const buf = Buffer.isBuffer(data) ? data : Buffer.from(data as ArrayBuffer);
      const seconds = buf.length / (SAMPLE_RATE * 2);
      meter.add(seconds);
      if (!stream) {
        try {
          stream = openStream();
        } catch (err) {
          log.warn({ err: err instanceof Error ? err.message.slice(0, 120) : "unknown" }, "google stream open failed");
          sendError(client, "upstream_error");
          client.close(CLOSE_UPSTREAM, "upstream_error");
          return;
        }
      }
      stream.write({ audio: buf });
      streamSeconds += seconds;
      if (streamSeconds >= MAX_STREAM_SECONDS) closeStream();
      return;
    }
    let type: unknown;
    try {
      type = (JSON.parse(data.toString()) as { type?: unknown }).type;
    } catch {
      return;
    }
    if (type === "finalize") closeStream();
    else if (type === "close") client.close(1000, "client_close");
  });

  client.on("close", finish);
  client.on("error", () => client.terminate());
  send({ type: "ready", languages, model });
  return { stop };
}
