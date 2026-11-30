import type { Config } from "../config.js";
import type { RelaySpec } from "./relay.js";

/** Parámetros de Deepgram que la app puede elegir. El resto los fija el servidor. */
const DEEPGRAM_ALLOWED = new Set([
  "model", "language", "interim_results", "punctuate", "smart_format", "endpointing",
  "utterance_end_ms", "vad_events", "keyterm", "keywords", "numerals", "filler_words",
  "profanity_filter", "no_delay", "diarize",
]);
const DEEPGRAM_MODELS = /^(nova-3|nova-2)(-[a-z]+)?$/;
const PARAM_VALUE = /^[\p{L}\p{N} '.,:_-]{1,100}$/u;
export const DEEPGRAM_SAMPLE_RATE = 16_000;

/** Construye la URL de Deepgram a partir de la consulta del cliente, filtrada. */
export function deepgramUrl(base: string, query: Record<string, unknown>): string {
  const out = new URLSearchParams();
  for (const [key, raw] of Object.entries(query)) {
    if (!DEEPGRAM_ALLOWED.has(key)) continue;
    const values = (Array.isArray(raw) ? raw : [raw]).map(String).filter((v) => PARAM_VALUE.test(v));
    if (key === "model" && !values.every((v) => DEEPGRAM_MODELS.test(v))) continue;
    const limited = key === "keyterm" || key === "keywords" ? values.slice(0, 50) : values.slice(0, 1);
    for (const v of limited) out.append(key, v);
  }
  if (!out.has("model")) out.set("model", "nova-3");
  // Formato fijo para que la medición del audio sea exacta.
  out.set("encoding", "linear16");
  out.set("sample_rate", String(DEEPGRAM_SAMPLE_RATE));
  out.set("channels", "1");
  out.set("mip_opt_out", "true");
  return `${base}?${out.toString()}`;
}

const DEEPGRAM_CLIENT_TYPES = new Set(["KeepAlive", "Finalize", "CloseStream"]);

export function deepgramSpec(cfg: Config, query: Record<string, unknown>): RelaySpec {
  return {
    provider: "relay_deepgram",
    upstreamUrl: deepgramUrl(cfg.DEEPGRAM_WS_URL, query),
    upstreamHeaders: { Authorization: `Token ${cfg.DEEPGRAM_API_KEY ?? ""}` },
    binaryAudioSeconds: (bytes) => bytes / (DEEPGRAM_SAMPLE_RATE * 2),
    filterClientText: (text) => {
      try {
        const msg = JSON.parse(text) as { type?: unknown };
        if (typeof msg.type === "string" && DEEPGRAM_CLIENT_TYPES.has(msg.type)) {
          return { forward: JSON.stringify({ type: msg.type }), audioSeconds: 0 };
        }
      } catch {
        // texto inválido: se descarta
      }
      return { forward: null, audioSeconds: 0 };
    },
  };
}

interface OpenAiMessage {
  type?: unknown;
  audio?: unknown;
  session?: {
    type?: unknown;
    audio?: { input?: { format?: { rate?: unknown }; transcription?: { model?: unknown } } };
  };
}

/**
 * OpenAI Realtime en modo transcripción. Solo se permiten los mensajes de transcripción:
 * nada que genere respuestas del modelo de voz (más caras), como response.create.
 */
export function openAiSpec(cfg: Config): RelaySpec {
  const models = new Set(cfg.OPENAI_TRANSCRIBE_MODELS.split(",").map((m) => m.trim()).filter(Boolean));
  let sampleRate = 24_000;
  return {
    provider: "relay_openai",
    upstreamUrl: `${cfg.OPENAI_REALTIME_URL}?intent=transcription`,
    upstreamHeaders: { Authorization: `Bearer ${cfg.OPENAI_API_KEY ?? ""}` },
    binaryAudioSeconds: null,
    filterClientText: (text) => {
      let msg: OpenAiMessage;
      try {
        msg = JSON.parse(text) as OpenAiMessage;
      } catch {
        return { forward: null, audioSeconds: 0 };
      }
      switch (msg.type) {
        case "session.update": {
          if (msg.session?.type !== "transcription") return { forward: null, audioSeconds: 0 };
          const model = msg.session.audio?.input?.transcription?.model;
          if (typeof model === "string" && !models.has(model)) return { forward: null, audioSeconds: 0 };
          const rate = msg.session.audio?.input?.format?.rate;
          if (typeof rate === "number" && rate >= 8000 && rate <= 48000) sampleRate = rate;
          return { forward: text, audioSeconds: 0 };
        }
        case "input_audio_buffer.append": {
          if (typeof msg.audio !== "string") return { forward: null, audioSeconds: 0 };
          const bytes = Math.floor((msg.audio.length * 3) / 4);
          return { forward: text, audioSeconds: bytes / (sampleRate * 2) };
        }
        case "input_audio_buffer.commit":
        case "input_audio_buffer.clear":
          return { forward: JSON.stringify({ type: msg.type }), audioSeconds: 0 };
        default:
          return { forward: null, audioSeconds: 0 };
      }
    },
  };
}
