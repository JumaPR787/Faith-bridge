import type { FastifyBaseLogger } from "fastify";
import WebSocket from "ws";
import { z } from "zod";
import type { Config } from "../../config.js";
import type { OpsGuard } from "../../ops/guard.js";
import type { DeviceService } from "../devices.js";
import { buildSystem, buildUser, cleanTranslation, languageName } from "./prompt.js";
import type { Streamer, TranslationProvider } from "./streamers.js";

const LANG = z.string().regex(/^[a-zA-Z]{2,3}(-[A-Za-z0-9]{2,8}){0,3}$/);
const Pair = z.object({ source: z.string().max(600), target: z.string().max(900) });

export const TranslateMessage = z.object({
  type: z.literal("translate"),
  id: z.string().min(1).max(64),
  provider: z.enum(["claude", "gemini", "openai"]),
  source: LANG.nullable().optional(),
  target: LANG,
  sourceName: z.string().max(40).optional(),
  targetName: z.string().max(40).optional(),
  text: z.string().min(1).max(2000),
  partial: z.boolean().default(false),
  context: z.array(Pair).max(5).default([]),
  glossary: z.array(Pair).max(80).default([]),
  verses: z.array(z.object({ reference: z.string().max(60), version: z.string().max(60), text: z.string().max(1500) })).max(3).default([]),
});
const CancelMessage = z.object({ type: z.literal("cancel"), id: z.string().min(1).max(64) });

export interface TranslateDeps {
  cfg: Config;
  devices: DeviceService;
  guard: OpsGuard;
  log: FastifyBaseLogger;
  streamers: Partial<Record<TranslationProvider, Streamer>>;
}

/**
 * WebSocket de traducción (una conexión abierta toda la sesión).
 * app → {"type":"translate", id, provider, source, target, text, partial, context, glossary, verses}
 *       {"type":"cancel", id}  (una traducción parcial que ya no sirve)
 * servidor → {"type":"delta", id, text}  fragmentos a medida que el modelo los escribe
 *            {"type":"done", id, text}   texto final limpio
 *            {"type":"error", id, code}
 * Varias traducciones pueden correr a la vez (la final de una frase y la parcial de la siguiente).
 */
export function handleTranslateSocket(socket: WebSocket, deviceId: string, deps: TranslateDeps): void {
  const inflight = new Map<string, AbortController>();
  let closed = false;

  const send = (msg: object) => {
    if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(msg));
  };

  const costPerMtok = (p: TranslationProvider): [number, number] => {
    const c = deps.cfg;
    if (p === "claude") return [c.COST_TRANSLATION_INPUT_USD_PER_MTOK, c.COST_TRANSLATION_OUTPUT_USD_PER_MTOK];
    if (p === "gemini") return [c.COST_GEMINI_INPUT_USD_PER_MTOK, c.COST_GEMINI_OUTPUT_USD_PER_MTOK];
    return [c.COST_OPENAI_INPUT_USD_PER_MTOK, c.COST_OPENAI_OUTPUT_USD_PER_MTOK];
  };

  const run = async (m: z.infer<typeof TranslateMessage>) => {
    const streamer = deps.streamers[m.provider];
    if (!streamer) return send({ type: "error", id: m.id, code: "provider_unavailable" });
    if (inflight.size >= deps.cfg.RELAY_TRANSLATION_MAX_INFLIGHT) return send({ type: "error", id: m.id, code: "busy" });
    if ((await deps.devices.remainingTranslationChars(deviceId)) < m.text.length) {
      return send({ type: "error", id: m.id, code: "quota_exhausted" });
    }
    if (await deps.guard.budgetReached()) return send({ type: "error", id: m.id, code: "daily_budget_reached" });

    const controller = new AbortController();
    inflight.get(m.id)?.abort();
    inflight.set(m.id, controller);
    const system = buildSystem(languageName(m.source, m.sourceName), languageName(m.target, m.targetName), m.glossary);
    const user = buildUser(m.text, m.partial, m.context, m.verses);
    let full = "";
    try {
      const result = await streamer(
        system,
        user,
        (delta) => {
          full += delta;
          send({ type: "delta", id: m.id, text: delta });
        },
        controller.signal,
      );
      const [inUsd, outUsd] = costPerMtok(m.provider);
      await deps.devices.addUsage(deviceId, 0, m.text.length);
      await deps.guard.addSpend(`relay_translate_${m.provider}`, result.inputTokens + result.outputTokens,
        (result.inputTokens * inUsd + result.outputTokens * outUsd) / 1_000_000);
      if (result.refused) return send({ type: "error", id: m.id, code: "refused" });
      const clean = cleanTranslation(full, m.text);
      if (clean === null) return send({ type: "error", id: m.id, code: "invalid_output" });
      send({ type: "done", id: m.id, text: clean });
    } catch (err) {
      if (controller.signal.aborted) {
        if (!closed) send({ type: "error", id: m.id, code: "cancelled" });
        return;
      }
      deps.log.warn({ provider: m.provider, err: err instanceof Error ? err.message.slice(0, 120) : "unknown" }, "relay translation failed");
      send({ type: "error", id: m.id, code: "provider_error" });
    } finally {
      if (inflight.get(m.id) === controller) inflight.delete(m.id);
    }
  };

  socket.on("message", (data, isBinary) => {
    if (isBinary) return;
    let raw: unknown;
    try {
      raw = JSON.parse(data.toString());
    } catch {
      return;
    }
    const cancel = CancelMessage.safeParse(raw);
    if (cancel.success) {
      inflight.get(cancel.data.id)?.abort();
      return;
    }
    const parsed = TranslateMessage.safeParse(raw);
    if (!parsed.success) {
      const id = typeof (raw as { id?: unknown })?.id === "string" ? (raw as { id: string }).id.slice(0, 64) : null;
      return send({ type: "error", id, code: "bad_request" });
    }
    void run(parsed.data).catch(() => send({ type: "error", id: parsed.data.id, code: "internal" }));
  });

  const heartbeat = setInterval(() => {
    if (socket.readyState === WebSocket.OPEN) socket.ping();
  }, 20_000);
  heartbeat.unref();

  socket.on("close", () => {
    closed = true;
    clearInterval(heartbeat);
    for (const c of inflight.values()) c.abort();
    inflight.clear();
  });
  socket.on("error", () => socket.terminate());
}
