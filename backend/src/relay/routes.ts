import type { FastifyInstance, FastifyReply, FastifyRequest } from "fastify";
import { z } from "zod";
import type { AppContext } from "../context.js";
import { getConfigValue } from "../db.js";
import { DeviceAuthError, DeviceRateLimitError } from "./devices.js";
import { relayGoogle } from "./google.js";
import { UsageMeter } from "./meter.js";
import { deepgramSpec, openAiSpec } from "./providers.js";
import { relay, type RelaySpec } from "./relay.js";
import { handleTranslateSocket } from "./translate/socket.js";
import type { Streamer, TranslationProvider } from "./translate/streamers.js";

const RegisterBody = z.object({
  platform: z.string().max(20).optional(),
  appVersion: z.string().max(40).optional(),
});

type Provider = "deepgram" | "openai" | "google";

declare module "fastify" {
  interface FastifyRequest {
    relayDeviceId?: string;
  }
}

/**
 * Rutas del relé v2 (Faith Bridge 2.0 nativa, sin cuenta):
 *   POST /v2/devices            alta de dispositivo → token
 *   GET  /v2/devices/me         uso y límites de hoy
 *   WS   /v2/stt/deepgram       relé transparente a Deepgram (misma API)
 *   WS   /v2/stt/openai         relé transparente a OpenAI Realtime (transcripción)
 *   WS   /v2/stt/google         Google STT v2 con protocolo simple (ver google.ts)
 *   WS   /v2/translate          traducción por streaming (Claude, Gemini, GPT-4o mini)
 * Todas las conexiones WebSocket llevan «Authorization: Bearer <token del dispositivo>».
 */
export function registerRelayRoutes(app: FastifyInstance, ctx: AppContext): void {
  const relayCtx = ctx.relay;
  if (!ctx.cfg.RELAY_ENABLED || !relayCtx) return;
  const { devices } = relayCtx;
  const openConnections = new Map<string, number>();

  app.post("/v2/devices", async (req, reply) => {
    const body = RegisterBody.safeParse(req.body ?? {});
    if (!body.success) return reply.code(400).send({ error: "bad_request" });
    try {
      const out = await devices.register(req.ip, body.data);
      return reply.code(201).send({
        ...out,
        limits: { sttSecondsPerDay: ctx.cfg.DEVICE_DAILY_STT_SECONDS, translationCharsPerDay: ctx.cfg.DEVICE_DAILY_TRANSLATION_CHARS },
      });
    } catch (err) {
      if (err instanceof DeviceRateLimitError) return reply.code(429).send({ error: "rate_limited" });
      throw err;
    }
  });

  app.get("/v2/devices/me", async (req, reply) => {
    try {
      const id = await devices.verify(req.headers.authorization);
      return reply.send({ deviceId: id, usage: await devices.usage(id), providers: availableProviders(ctx), translators: availableTranslators(ctx) });
    } catch (err) {
      if (err instanceof DeviceAuthError) return reply.code(401).send({ error: "unauthorized" });
      throw err;
    }
  });

  /** Valida antes de aceptar el WebSocket, para responder con un código HTTP claro. */
  const gate = (provider: Provider) => async (req: FastifyRequest, reply: FastifyReply) => {
    let deviceId: string;
    try {
      deviceId = await devices.verify(req.headers.authorization);
    } catch (err) {
      if (err instanceof DeviceAuthError) return reply.code(401).send({ error: "unauthorized" });
      throw err;
    }
    if (!availableProviders(ctx).includes(provider)) return reply.code(503).send({ error: "provider_unavailable" });
    // Mismo interruptor y presupuesto que las sesiones en vivo de la app actual.
    if (!(await getConfigValue(ctx.db, "live_sessions_enabled", true))) return reply.code(503).send({ error: "service_paused" });
    if (await ctx.guard.budgetReached()) return reply.code(503).send({ error: "daily_budget_reached" });
    if ((await devices.remainingSttSeconds(deviceId)) <= 0) return reply.code(429).send({ error: "quota_exhausted" });
    if ((openConnections.get(deviceId) ?? 0) >= ctx.cfg.RELAY_MAX_CONNECTIONS_PER_DEVICE) {
      return reply.code(429).send({ error: "too_many_connections" });
    }
    req.relayDeviceId = deviceId;
  };

  const start = async (provider: Provider, socket: import("ws").WebSocket, req: FastifyRequest) => {
    const deviceId = req.relayDeviceId!;
    openConnections.set(deviceId, (openConnections.get(deviceId) ?? 0) + 1);
    const onEnd = () => {
      const n = (openConnections.get(deviceId) ?? 1) - 1;
      if (n <= 0) openConnections.delete(deviceId);
      else openConnections.set(deviceId, n);
    };
    const remaining = await devices.remainingSttSeconds(deviceId);
    const query = (req.query ?? {}) as Record<string, unknown>;
    let handle: { stop: (r: "quota_exhausted" | "daily_budget_reached") => void } | null = null;
    const usd = provider === "deepgram" ? ctx.cfg.COST_STT_USD_PER_MIN : provider === "openai" ? ctx.cfg.COST_OPENAI_STT_USD_PER_MIN : ctx.cfg.COST_GOOGLE_STT_USD_PER_MIN;
    const meter = new UsageMeter(devices, ctx.guard, ctx.log, deviceId, `relay_${provider}`, usd, remaining, (reason) => handle?.stop(reason), relayCtx.meterFlushMs);
    if (provider === "google") {
      handle = relayGoogle(socket, ctx.cfg, relayCtx.google!, query, meter, ctx.log, onEnd);
    } else {
      const spec: RelaySpec = provider === "deepgram" ? deepgramSpec(ctx.cfg, query) : openAiSpec(ctx.cfg);
      handle = relay(socket, spec, meter, ctx.log, onEnd);
    }
  };

  const translateGate = async (req: FastifyRequest, reply: FastifyReply) => {
    try {
      req.relayDeviceId = await devices.verify(req.headers.authorization);
    } catch (err) {
      if (err instanceof DeviceAuthError) return reply.code(401).send({ error: "unauthorized" });
      throw err;
    }
    if (availableTranslators(ctx).length === 0) return reply.code(503).send({ error: "provider_unavailable" });
    if (!(await getConfigValue(ctx.db, "text_translation_enabled", true))) return reply.code(503).send({ error: "service_paused" });
  };
  app.get("/v2/translate", { websocket: true, preValidation: translateGate }, (socket, req) => {
    handleTranslateSocket(socket, req.relayDeviceId!, {
      cfg: ctx.cfg,
      devices,
      guard: ctx.guard,
      log: ctx.log,
      streamers: relayCtx.streamers ?? {},
    });
  });

  for (const provider of ["deepgram", "openai", "google"] as const) {
    app.get(`/v2/stt/${provider}`, { websocket: true, preValidation: gate(provider) }, (socket, req) => {
      void start(provider, socket, req).catch((err) => {
        ctx.log.error({ err: err instanceof Error ? err.message.slice(0, 120) : "unknown" }, "relay start failed");
        socket.close(1011, "internal");
      });
    });
  }
}

export function availableTranslators(ctx: AppContext): TranslationProvider[] {
  return Object.keys(ctx.relay?.streamers ?? {}) as TranslationProvider[];
}

export function availableProviders(ctx: AppContext): Provider[] {
  const out: Provider[] = [];
  if (ctx.cfg.DEEPGRAM_API_KEY) out.push("deepgram");
  if (ctx.cfg.OPENAI_API_KEY) out.push("openai");
  if (ctx.relay?.google && ctx.cfg.GOOGLE_CLOUD_PROJECT) out.push("google");
  return out;
}
