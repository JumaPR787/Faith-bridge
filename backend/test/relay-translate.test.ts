import { createServer, type IncomingMessage, type Server } from "node:http";
import type { AddressInfo } from "node:net";
import { afterEach, describe, expect, it } from "vitest";
import WebSocket from "ws";
import { buildApp, createFastify } from "../src/app.js";
import { createTokenVerifier } from "../src/auth.js";
import type { AppContext } from "../src/context.js";
import { ChurchRegistry } from "../src/church/registry.js";
import { SessionRegistry } from "../src/live/session.js";
import { OpsGuard } from "../src/ops/guard.js";
import { FakeSttProvider } from "../src/providers/stt/fake.js";
import { FakeTranslator } from "../src/providers/translation/fake.js";
import { QuotaService } from "../src/quota/quota.js";
import { DeviceService } from "../src/relay/devices.js";
import { buildSystem, buildUser, cleanTranslation } from "../src/relay/translate/prompt.js";
import { claudeStreamer, geminiStreamer, openAiStreamer, type Streamer } from "../src/relay/translate/streamers.js";
import { FakeRevenueCat, testConfig, testDb } from "./helpers.js";

/** Servidor HTTP que responde con eventos SSE y guarda la última petición. */
async function sseServer(events: string[]): Promise<{ url: string; last: () => { path: string; headers: IncomingMessage["headers"]; body: any }; close: () => Promise<void> }> {
  let last: { path: string; headers: IncomingMessage["headers"]; body: any } | null = null;
  const server: Server = createServer((req, res) => {
    let raw = "";
    req.on("data", (c) => (raw += c));
    req.on("end", () => {
      last = { path: req.url ?? "", headers: req.headers, body: raw ? JSON.parse(raw) : null };
      res.writeHead(200, { "content-type": "text/event-stream" });
      for (const e of events) res.write(e);
      res.end();
    });
  });
  await new Promise<void>((r) => server.listen(0, "127.0.0.1", () => r()));
  return {
    url: `http://127.0.0.1:${(server.address() as AddressInfo).port}`,
    last: () => last!,
    close: () => new Promise<void>((r) => server.close(() => r())),
  };
}

const sse = (event: string | null, data: object | string) =>
  `${event ? `event: ${event}\n` : ""}data: ${typeof data === "string" ? data : JSON.stringify(data)}\n\n`;

describe("translation streamers", () => {
  const cfgBase = { RELAY_ENABLED: "true", DEVICE_TOKEN_SECRET: "device-secret-device-secret-0123456789" };

  it("Claude streams text deltas through the official SDK with low effort and no sampling params", async () => {
    const srv = await sseServer([
      sse("message_start", { type: "message_start", message: { id: "msg_1", type: "message", role: "assistant", model: "claude-haiku-5-5", content: [], stop_reason: null, stop_sequence: null, usage: { input_tokens: 120, output_tokens: 0 } } }),
      sse("content_block_start", { type: "content_block_start", index: 0, content_block: { type: "text", text: "" } }),
      sse("content_block_delta", { type: "content_block_delta", index: 0, delta: { type: "text_delta", text: "God " } }),
      sse("content_block_delta", { type: "content_block_delta", index: 0, delta: { type: "text_delta", text: "is love." } }),
      sse("content_block_stop", { type: "content_block_stop", index: 0 }),
      sse("message_delta", { type: "message_delta", delta: { stop_reason: "end_turn", stop_sequence: null }, usage: { output_tokens: 5 } }),
      sse("message_stop", { type: "message_stop" }),
    ]);
    const cfg = testConfig({ ...cfgBase, ANTHROPIC_API_KEY: "sk-test", ANTHROPIC_BASE_URL: srv.url, TRANSLATION_MODEL: "claude-haiku-5-5" });
    const deltas: string[] = [];
    const r = await claudeStreamer(cfg)("SYS", "USER", (d) => deltas.push(d), new AbortController().signal);
    expect(deltas.join("")).toBe("God is love.");
    expect(r).toEqual({ inputTokens: 120, outputTokens: 5, refused: false });
    const req = srv.last();
    expect(req.path).toBe("/v1/messages");
    expect(req.headers.authorization ?? req.headers["x-api-key"]).toMatch(/sk-test$/);
    expect(req.headers["anthropic-version"]).toBe("2026-10-21");
    expect(req.body.model).toBe("claude-haiku-5-5");
    expect(req.body.stream).toBe(true);
    expect(req.body.output_config).toEqual({ effort: "low" });
    expect(req.body.thinking).toEqual({ type: "disabled" });
    expect(req.body.temperature).toBeUndefined();
    await srv.close();
  });

  it("Gemini and OpenAI parse their SSE formats", async () => {
    const gem = await sseServer([
      sse(null, { candidates: [{ content: { parts: [{ text: "Dieu " }] } }] }),
      sse(null, { candidates: [{ content: { parts: [{ text: "est amour." }] }, finishReason: "STOP" }], usageMetadata: { promptTokenCount: 50, candidatesTokenCount: 4 } }),
    ]);
    const oa = await sseServer([
      sse(null, { choices: [{ delta: { content: "Deus " } }] }),
      sse(null, { choices: [{ delta: { content: "é amor." }, finish_reason: "stop" }] }),
      sse(null, { choices: [], usage: { prompt_tokens: 40, completion_tokens: 3 } }),
      sse(null, "[DONE]"),
    ]);
    const cfg = testConfig({ ...cfgBase, GEMINI_API_KEY: "g", GEMINI_BASE_URL: gem.url, OPENAI_API_KEY: "o", OPENAI_BASE_URL: oa.url });
    const g: string[] = [];
    expect(await geminiStreamer(cfg)("S", "U", (d) => g.push(d), new AbortController().signal)).toEqual({ inputTokens: 50, outputTokens: 4, refused: false });
    expect(g.join("")).toBe("Dieu est amour.");
    expect(gem.last().path).toBe("/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse");
    expect(gem.last().headers["x-goog-api-key"]).toBe("g");
    expect(gem.last().body.generationConfig.thinkingConfig).toEqual({ thinkingBudget: 0 });
    const o: string[] = [];
    expect(await openAiStreamer(cfg)("S", "U", (d) => o.push(d), new AbortController().signal)).toEqual({ inputTokens: 40, outputTokens: 3, refused: false });
    expect(o.join("")).toBe("Deus é amor.");
    expect(oa.last().body.model).toBe("gpt-4o-mini");
    await gem.close();
    await oa.close();
  });

  it("prompt marks partial segments, verse quotes and keeps transcript as data", () => {
    const sys = buildSystem("Spanish", "Haitian Creole", [{ source: "Espíritu Santo", target: "Sentespri" }]);
    expect(sys).toContain("Espíritu Santo = Sentespri");
    expect(sys).toContain('partial="true"');
    const user = buildUser("Porque de tal <manera>", true, [{ source: "Hola", target: "Bonjou" }], [{ reference: "Juan 3:16", version: "KJV", text: "For God so loved" }]);
    expect(user).toContain('<segment partial="true">Porque de tal ‹manera›</segment>');
    expect(user).toContain('<verse reference="Juan 3:16" version="KJV">For God so loved</verse>');
    expect(cleanTranslation('"Hello"', "Hola")).toBe("Hello");
    expect(cleanTranslation("x".repeat(500), "Hola")).toBeNull();
  });
});

describe("/v2/translate WebSocket", () => {
  let close: (() => Promise<void>) | null = null;
  afterEach(async () => {
    await close?.();
    close = null;
  });

  async function start(streamers: Record<string, Streamer>, extra: Record<string, string> = {}) {
    const cfg = testConfig({ RELAY_ENABLED: "true", DEVICE_TOKEN_SECRET: "device-secret-device-secret-0123456789", DEVICE_REGISTRATIONS_PER_HOUR: "50", ...extra });
    const app = createFastify("fatal");
    const db = testDb();
    const devices = new DeviceService(db, cfg);
    const ctx: AppContext = {
      cfg, db, log: app.log, verifyToken: createTokenVerifier(cfg), stt: new FakeSttProvider(1), translator: new FakeTranslator(),
      revenuecat: new FakeRevenueCat(), quota: new QuotaService(cfg), guard: new OpsGuard(db, cfg, app.log), registry: new SessionRegistry(),
      church: new ChurchRegistry(db, app.log), deleteAuthUser: async () => undefined,
      relay: { devices, streamers },
    };
    await buildApp(ctx, app);
    await app.listen({ port: 0, host: "127.0.0.1" });
    const port = (app.server.address() as AddressInfo).port;
    close = () => app.close();
    const reg = await fetch(`http://127.0.0.1:${port}/v2/devices`, { method: "POST", headers: { "content-type": "application/json" }, body: "{}" });
    const { token, deviceId } = (await reg.json()) as { token: string; deviceId: string };
    const ws = new WebSocket(`ws://127.0.0.1:${port}/v2/translate`, { headers: { authorization: `Bearer ${token}` } });
    const messages: any[] = [];
    ws.on("message", (d) => messages.push(JSON.parse(d.toString())));
    await new Promise((r) => ws.once("open", r));
    return { ws, messages, devices, deviceId };
  }

  const until = async (cond: () => boolean, ms = 3000) => {
    const t0 = Date.now();
    while (!cond()) {
      if (Date.now() - t0 > ms) throw new Error("timeout");
      await new Promise((r) => setTimeout(r, 10));
    }
  };

  const req = (id: string, extra: object = {}) =>
    JSON.stringify({ type: "translate", id, provider: "claude", source: "es", target: "en", text: "Dios es amor", partial: false, ...extra });

  it("streams deltas then the clean final text, and meters characters", async () => {
    let seen: { system: string; user: string } | null = null;
    const fake: Streamer = async (system, user, onText) => {
      seen = { system, user };
      onText("God ");
      onText("is love");
      return { inputTokens: 10, outputTokens: 3, refused: false };
    };
    const { ws, messages, devices, deviceId } = await start({ claude: fake });
    ws.send(req("u1", { context: [{ source: "Hola", target: "Hello" }], glossary: [{ source: "Dios", target: "God" }] }));
    await until(() => messages.some((m) => m.type === "done"));
    expect(messages).toEqual([
      { type: "delta", id: "u1", text: "God " },
      { type: "delta", id: "u1", text: "is love" },
      { type: "done", id: "u1", text: "God is love" },
    ]);
    expect(seen!.system).toContain("from Spanish into English");
    expect(seen!.user).toContain("<recent_context>");
    // El uso se guarda antes de enviar «done».
    expect((await devices.usage(deviceId)).translationChars).toBe("Dios es amor".length);
    ws.close();
  });

  it("cancels a superseded partial translation", async () => {
    const fake: Streamer = (_s, _u, onText, signal) =>
      new Promise((resolve, reject) => {
        onText("Because");
        signal.addEventListener("abort", () => reject(new Error("aborted")));
      });
    const { ws, messages } = await start({ claude: fake });
    ws.send(req("u2r1", { partial: true }));
    await until(() => messages.length === 1);
    ws.send(JSON.stringify({ type: "cancel", id: "u2r1" }));
    await until(() => messages.some((m) => m.type === "error"));
    expect(messages[1]).toEqual({ type: "error", id: "u2r1", code: "cancelled" });
    ws.close();
  });

  it("rejects bad requests, unknown providers and exhausted quota", async () => {
    const fake: Streamer = async (_s, _u, onText) => {
      onText("ok");
      return { inputTokens: 1, outputTokens: 1, refused: false };
    };
    const { ws, messages } = await start({ claude: fake }, { DEVICE_DAILY_TRANSLATION_CHARS: "5" });
    ws.send(JSON.stringify({ type: "translate", id: "x", provider: "claude", target: "en" }));
    ws.send(req("y", { provider: "gemini" }));
    ws.send(req("z"));
    await until(() => messages.length === 3);
    expect(messages).toContainEqual({ type: "error", id: "x", code: "bad_request" });
    expect(messages).toContainEqual({ type: "error", id: "y", code: "provider_unavailable" });
    expect(messages).toContainEqual({ type: "error", id: "z", code: "quota_exhausted" });
    ws.close();
  });

  it("reports refusals", async () => {
    const fake: Streamer = async () => ({ inputTokens: 1, outputTokens: 0, refused: true });
    const { ws, messages } = await start({ claude: fake });
    ws.send(req("r"));
    await until(() => messages.length === 1);
    expect(messages[0]).toEqual({ type: "error", id: "r", code: "refused" });
    ws.close();
  });
});
