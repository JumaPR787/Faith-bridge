import Anthropic from "@anthropic-ai/sdk";
import type { Config } from "../../config.js";

export type TranslationProvider = "claude" | "gemini" | "openai";

export interface StreamResult {
  inputTokens: number;
  outputTokens: number;
  refused: boolean;
}

/** Envía cada fragmento de texto a [onText] a medida que llega; resuelve al terminar. */
export type Streamer = (system: string, user: string, onText: (delta: string) => void, signal: AbortSignal) => Promise<StreamResult>;

export class ProviderError extends Error {
  constructor(public readonly status: number) {
    super(`provider_http_${status}`);
  }
}

/** Lee un cuerpo SSE y entrega el contenido de cada línea «data:». */
export async function readSse(body: ReadableStream<Uint8Array>, onData: (data: string) => void): Promise<void> {
  const reader = body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";
  for (;;) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let nl: number;
    while ((nl = buffer.indexOf("\n")) >= 0) {
      const line = buffer.slice(0, nl).replace(/\r$/, "");
      buffer = buffer.slice(nl + 1);
      if (line.startsWith("data:")) onData(line.slice(5).trimStart());
    }
  }
  if (buffer.startsWith("data:")) onData(buffer.slice(5).trimStart());
}

/** Modelos de Claude en los que se puede apagar el razonamiento con esfuerzo bajo. */
const CLAUDE_THINKING_DISABLE_OK = new Set(["claude-haiku-5-5"]);

/**
 * Claude con el SDK oficial, por streaming. Esfuerzo bajo y sin razonamiento en Haiku 5.5:
 * es una traducción corta y lo que importa es la primera palabra cuanto antes.
 * No se envía temperature (Haiku 5.5 la rechaza con 400).
 */
export function claudeStreamer(cfg: Config): Streamer {
  const client = new Anthropic({
    apiKey: cfg.ANTHROPIC_API_KEY ?? "",
    maxRetries: 1,
    timeout: cfg.TRANSLATION_TIMEOUT_MS,
    ...(cfg.ANTHROPIC_BASE_URL ? { baseURL: cfg.ANTHROPIC_BASE_URL } : {}),
  });
  const model = cfg.TRANSLATION_MODEL;
  return async (system, user, onText, signal) => {
    const stream = client.messages.stream(
      {
        model,
        max_tokens: 1024,
        system: [{ type: "text", text: system, cache_control: { type: "ephemeral" } }],
        messages: [{ role: "user", content: user }],
        output_config: { effort: "low" },
        ...(CLAUDE_THINKING_DISABLE_OK.has(model) ? { thinking: { type: "disabled" as const } } : {}),
      },
      { signal },
    );
    for await (const event of stream) {
      if (event.type === "content_block_delta" && event.delta.type === "text_delta") onText(event.delta.text);
    }
    const final = await stream.finalMessage();
    return {
      inputTokens: final.usage.input_tokens,
      outputTokens: final.usage.output_tokens,
      refused: final.stop_reason === "refusal",
    };
  };
}

/** Gemini Flash (REST, streamGenerateContent con SSE). Sin razonamiento para bajar la latencia. */
export function geminiStreamer(cfg: Config, fetchImpl: typeof fetch = fetch): Streamer {
  return async (system, user, onText, signal) => {
    const url = `${cfg.GEMINI_BASE_URL}/v1beta/models/${encodeURIComponent(cfg.GEMINI_MODEL)}:streamGenerateContent?alt=sse`;
    const res = await fetchImpl(url, {
      method: "POST",
      headers: { "content-type": "application/json", "x-goog-api-key": cfg.GEMINI_API_KEY ?? "" },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: system }] },
        contents: [{ role: "user", parts: [{ text: user }] }],
        generationConfig: { temperature: 0.2, maxOutputTokens: 1024, thinkingConfig: { thinkingBudget: 0 } },
      }),
      signal,
    });
    if (!res.ok || !res.body) throw new ProviderError(res.status);
    let inputTokens = 0;
    let outputTokens = 0;
    let refused = false;
    await readSse(res.body, (data) => {
      let chunk: {
        candidates?: Array<{ content?: { parts?: Array<{ text?: string }> }; finishReason?: string }>;
        usageMetadata?: { promptTokenCount?: number; candidatesTokenCount?: number };
        promptFeedback?: { blockReason?: string };
      };
      try {
        chunk = JSON.parse(data);
      } catch {
        return;
      }
      if (chunk.promptFeedback?.blockReason) refused = true;
      const cand = chunk.candidates?.[0];
      if (cand?.finishReason === "SAFETY") refused = true;
      for (const part of cand?.content?.parts ?? []) if (part.text) onText(part.text);
      if (chunk.usageMetadata) {
        inputTokens = chunk.usageMetadata.promptTokenCount ?? inputTokens;
        outputTokens = chunk.usageMetadata.candidatesTokenCount ?? outputTokens;
      }
    });
    return { inputTokens, outputTokens, refused };
  };
}

/** GPT-4o mini (Chat Completions con stream). */
export function openAiStreamer(cfg: Config, fetchImpl: typeof fetch = fetch): Streamer {
  return async (system, user, onText, signal) => {
    const res = await fetchImpl(`${cfg.OPENAI_BASE_URL}/v1/chat/completions`, {
      method: "POST",
      headers: { "content-type": "application/json", authorization: `Bearer ${cfg.OPENAI_API_KEY ?? ""}` },
      body: JSON.stringify({
        model: cfg.OPENAI_TRANSLATION_MODEL,
        stream: true,
        stream_options: { include_usage: true },
        temperature: 0.2,
        max_tokens: 1024,
        messages: [
          { role: "system", content: system },
          { role: "user", content: user },
        ],
      }),
      signal,
    });
    if (!res.ok || !res.body) throw new ProviderError(res.status);
    let inputTokens = 0;
    let outputTokens = 0;
    let refused = false;
    await readSse(res.body, (data) => {
      if (data === "[DONE]") return;
      let chunk: {
        choices?: Array<{ delta?: { content?: string; refusal?: string }; finish_reason?: string }>;
        usage?: { prompt_tokens?: number; completion_tokens?: number };
      };
      try {
        chunk = JSON.parse(data);
      } catch {
        return;
      }
      const choice = chunk.choices?.[0];
      if (choice?.delta?.refusal || choice?.finish_reason === "content_filter") refused = true;
      if (choice?.delta?.content) onText(choice.delta.content);
      if (chunk.usage) {
        inputTokens = chunk.usage.prompt_tokens ?? 0;
        outputTokens = chunk.usage.completion_tokens ?? 0;
      }
    });
    return { inputTokens, outputTokens, refused };
  };
}
