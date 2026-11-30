import type { AddressInfo } from "node:net";
import { EventEmitter } from "node:events";
import { afterAll, afterEach, beforeAll, describe, expect, it } from "vitest";
import WebSocket, { WebSocketServer } from "ws";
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
import type { GoogleStream, GoogleStreamingResponse } from "../src/relay/google.js";
import { deepgramUrl } from "../src/relay/providers.js";
import { FakeRevenueCat, testConfig, testDb } from "./helpers.js";

/** Proveedor falso: un servidor WebSocket que registra lo que recibe. */
class FakeUpstream {
  wss: WebSocketServer;
  connections: Array<{ url: string; auth: string | undefined; messages: Array<{ data: string; binary: boolean }>; ws: WebSocket }> = [];
  constructor() {
    this.wss = new WebSocketServer({ port: 0, host: "127.0.0.1" });
    this.wss.on("connection", (ws, req) => {
      const conn = { url: req.url ?? "", auth: req.headers.authorization, messages: [] as Array<{ data: string; binary: boolean }>, ws };
      this.connections.push(conn);
      ws.on("message", (data, binary) => conn.messages.push({ data: binary ? `bin:${(data as Buffer).length}` : data.toString(), binary }));
    });
  }
  get url() {
    return `ws://127.0.0.1:${(this.wss.address() as AddressInfo).port}`;
  }
  close() {
    for (const c of this.wss.clients) c.terminate();
    return new Promise<void>((r) => this.wss.close(() => r()));
  }
}

class FakeGoogleStream extends EventEmitter implements GoogleStream {
  requests: object[] = [];
  endedFlag = false;
  write(request: object): boolean {
    this.requests.push(request);
    return true;
  }
  end(): void {
    this.endedFlag = true;
  }
  respond(r: GoogleStreamingResponse) {
    this.emit("data", r);
  }
}

const wait = (ms: number) => new Promise((r) => setTimeout(r, ms));
async function until(cond: () => boolean, ms = 3000) {
  const t0 = Date.now();
  while (!cond()) {
    if (Date.now() - t0 > ms) throw new Error("timeout");
    await wait(10);
  }
}

async function untilUsage(ctx: AppContext, deviceId: string, seconds: number, ms = 5000) {
  const t0 = Date.now();
  for (;;) {
    const u = await ctx.relay!.devices.usage(deviceId);
    if (Math.abs(u.sttSeconds - seconds) < 1e-3) return u;
    if (Date.now() - t0 > ms) throw new Error(`usage ${u.sttSeconds} != ${seconds}`);
    await wait(25);
  }
}

class Client {
  ws: WebSocket;
  messages: Array<Record<string, unknown>> = [];
  closeCode: number | null = null;
  status: number | null = null;
  opened: Promise<void>;
  constructor(url: string, token?: string) {
    this.ws = new WebSocket(url, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
    this.ws.on("message", (d) => this.messages.push(JSON.parse(d.toString())));
    this.ws.on("close", (code) => (this.closeCode = code));
    this.ws.on("unexpected-response", (_req, res) => {
      this.status = res.statusCode ?? 0;
      this.closeCode = -1;
    });
    this.ws.on("error", () => undefined);
    this.opened = new Promise((resolve) => this.ws.once("open", () => resolve()));
  }
}

describe("relay v2 (device keys, Deepgram, OpenAI, Google)", () => {
  const deepgram = new FakeUpstream();
  const openai = new FakeUpstream();
  const googleStreams: FakeGoogleStream[] = [];
  let baseUrl = "";
  let wsBase = "";
  let close: () => Promise<void>;
  let ctx: AppContext;

  async function start(extra: Record<string, string> = {}) {
    const cfg = testConfig({
      RELAY_ENABLED: "true",
      DEVICE_TOKEN_SECRET: "device-secret-device-secret-0123456789",
      DEEPGRAM_API_KEY: "dg-server-key",
      DEEPGRAM_WS_URL: deepgram.url,
      OPENAI_API_KEY: "oa-server-key",
      OPENAI_REALTIME_URL: openai.url,
      GOOGLE_CLOUD_PROJECT: "test-project",
      DEVICE_REGISTRATIONS_PER_HOUR: "50",
      ...extra,
    });
    const app = createFastify("fatal");
    const db = testDb();
    ctx = {
      cfg,
      db,
      log: app.log,
      verifyToken: createTokenVerifier(cfg),
      stt: new FakeSttProvider(1),
      translator: new FakeTranslator(),
      revenuecat: new FakeRevenueCat(),
      quota: new QuotaService(cfg),
      guard: new OpsGuard(db, cfg, app.log),
      registry: new SessionRegistry(),
      church: new ChurchRegistry(db, app.log),
      deleteAuthUser: async () => undefined,
      relay: {
        devices: new DeviceService(db, cfg),
        google: () => {
          const s = new FakeGoogleStream();
          googleStreams.push(s);
          return s;
        },
        meterFlushMs: 50,
      },
    };
    await buildApp(ctx, app);
    await app.listen({ port: 0, host: "127.0.0.1" });
    const port = (app.server.address() as AddressInfo).port;
    baseUrl = `http://127.0.0.1:${port}`;
    wsBase = `ws://127.0.0.1:${port}`;
    close = () => app.close();
  }

  async function register(): Promise<{ token: string; deviceId: string }> {
    const res = await fetch(`${baseUrl}/v2/devices`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ platform: "android", appVersion: "2.0.0" }),
    });
    expect(res.status).toBe(201);
    return (await res.json()) as { token: string; deviceId: string };
  }

  beforeAll(async () => {
    await testDb().query("update public.app_config set value = 'true'::jsonb where key = 'live_sessions_enabled'");
  });
  afterEach(async () => {
    await close?.();
    deepgram.connections.length = 0;
    openai.connections.length = 0;
    googleStreams.length = 0;
  });
  afterAll(async () => {
    await deepgram.close();
    await openai.close();
  });

  it("registers a device and reports today's usage; rejects bad tokens", async () => {
    await start();
    const { token, deviceId } = await register();
    const me = await fetch(`${baseUrl}/v2/devices/me`, { headers: { authorization: `Bearer ${token}` } });
    expect(me.status).toBe(200);
    const body = (await me.json()) as { deviceId: string; usage: { sttSeconds: number; sttLimitSeconds: number }; providers: string[] };
    expect(body.deviceId).toBe(deviceId);
    expect(body.usage.sttSeconds).toBe(0);
    expect(body.usage.sttLimitSeconds).toBe(4 * 3600);
    expect(body.providers).toEqual(["deepgram", "openai", "google"]);
    expect((await fetch(`${baseUrl}/v2/devices/me`, { headers: { authorization: "Bearer nope" } })).status).toBe(401);
    expect((await fetch(`${baseUrl}/v2/devices/me`)).status).toBe(401);
  });

  it("revoked devices are rejected", async () => {
    await start();
    const { token, deviceId } = await register();
    await ctx.relay!.devices.revoke(deviceId);
    expect((await fetch(`${baseUrl}/v2/devices/me`, { headers: { authorization: `Bearer ${token}` } })).status).toBe(401);
  });

  it("limits device registrations per IP", async () => {
    await start({ DEVICE_REGISTRATIONS_PER_HOUR: "2" });
    await register();
    await register();
    const res = await fetch(`${baseUrl}/v2/devices`, { method: "POST", headers: { "content-type": "application/json" }, body: "{}" });
    expect(res.status).toBe(429);
  });

  it("relays Deepgram with the server key, forced audio format and filtered messages", async () => {
    await start();
    const { token, deviceId } = await register();
    const c = new Client(`${wsBase}/v2/stt/deepgram?model=nova-3&language=es&interim_results=true&keyterm=Esp%C3%ADritu%20Santo&encoding=opus&evil=1`, token);
    await c.opened;
    c.ws.send(Buffer.alloc(32000)); // 1 s de audio
    c.ws.send(JSON.stringify({ type: "KeepAlive" }));
    c.ws.send(JSON.stringify({ type: "Something" }));
    await until(() => deepgram.connections[0]?.messages.length === 2);
    const up = deepgram.connections[0]!;
    expect(up.auth).toBe("Token dg-server-key");
    const params = new URL(up.url, "ws://x").searchParams;
    expect(params.get("encoding")).toBe("linear16");
    expect(params.get("sample_rate")).toBe("16000");
    expect(params.get("keyterm")).toBe("Espíritu Santo");
    expect(params.has("evil")).toBe(false);
    expect(up.messages.map((m) => m.data)).toEqual(["bin:32000", '{"type":"KeepAlive"}']);

    up.ws.send(JSON.stringify({ type: "Results", is_final: true }));
    await until(() => c.messages.length === 1);
    expect(c.messages[0]).toEqual({ type: "Results", is_final: true });

    c.ws.close();
    await until(() => c.closeCode !== null);
    await untilUsage(ctx, deviceId, 1);
  });

  it("cuts the stream when the daily quota runs out and refuses new connections", async () => {
    await start({ DEVICE_DAILY_STT_SECONDS: "1" });
    const { token } = await register();
    const c = new Client(`${wsBase}/v2/stt/deepgram?language=en`, token);
    await c.opened;
    c.ws.send(Buffer.alloc(16000));
    c.ws.send(Buffer.alloc(16000));
    await until(() => c.closeCode !== null);
    expect(c.closeCode).toBe(4002);
    expect(c.messages).toContainEqual({ type: "fb_error", code: "quota_exhausted" });
    const again = new Client(`${wsBase}/v2/stt/deepgram?language=en`, token);
    await until(() => again.closeCode !== null);
    expect(again.status).toBe(429);
  });

  it("relays OpenAI transcription messages only and meters base64 audio", async () => {
    await start();
    const { token, deviceId } = await register();
    const c = new Client(`${wsBase}/v2/stt/openai`, token);
    await c.opened;
    const session = { type: "session.update", session: { type: "transcription", audio: { input: { format: { type: "audio/pcm", rate: 24000 }, transcription: { model: "gpt-4o-transcribe" } } } } };
    c.ws.send(JSON.stringify(session));
    c.ws.send(JSON.stringify({ type: "response.create" }));
    c.ws.send(JSON.stringify({ type: "session.update", session: { type: "realtime" } }));
    c.ws.send(JSON.stringify({ type: "input_audio_buffer.append", audio: Buffer.alloc(48000).toString("base64") }));
    c.ws.send(JSON.stringify({ type: "input_audio_buffer.commit" }));
    await until(() => openai.connections[0]?.messages.length === 3, 8000);
    const up = openai.connections[0]!;
    expect(up.auth).toBe("Bearer oa-server-key");
    expect(up.url).toBe("/?intent=transcription");
    expect(up.messages.map((m) => JSON.parse(m.data).type)).toEqual(["session.update", "input_audio_buffer.append", "input_audio_buffer.commit"]);
    c.ws.close();
    await until(() => c.closeCode !== null);
    await untilUsage(ctx, deviceId, 1);
  });

  it("translates Google streaming results to the simple protocol and rotates on finalize", async () => {
    await start();
    const { token } = await register();
    const c = new Client(`${wsBase}/v2/stt/google?language=es-US`, token);
    await c.opened;
    await until(() => c.messages.length === 1);
    expect(c.messages[0]).toMatchObject({ type: "ready", languages: ["es-US"] });
    c.ws.send(Buffer.alloc(3200));
    await until(() => googleStreams.length === 1 && googleStreams[0]!.requests.length === 2);
    const first = googleStreams[0]!;
    expect(first.requests[0]).toMatchObject({
      recognizer: "projects/test-project/locations/global/recognizers/_",
      streamingConfig: { config: { languageCodes: ["es-US"], model: "long" }, streamingFeatures: { interimResults: true } },
    });
    first.respond({ results: [{ alternatives: [{ transcript: "hola" }], isFinal: false, stability: 0.8, resultEndOffset: { seconds: 1, nanos: 500_000_000 } }] });
    await until(() => c.messages.length === 2);
    expect(c.messages[1]).toEqual({ type: "result", text: "hola", isFinal: false, stability: 0.8, language: "es-US", endMs: 1500 });
    c.ws.send(JSON.stringify({ type: "finalize" }));
    await until(() => first.endedFlag);
    c.ws.send(Buffer.alloc(3200));
    await until(() => googleStreams.length === 2);
    c.ws.close();
  });

  it("is disabled unless RELAY_ENABLED", async () => {
    await start({ RELAY_ENABLED: "false" });
    const res = await fetch(`${baseUrl}/v2/devices`, { method: "POST", headers: { "content-type": "application/json" }, body: "{}" });
    expect(res.status).toBe(404);
  });

  it("deepgramUrl keeps only allowed parameters and safe values", () => {
    const u = new URL(deepgramUrl("wss://dg/v1/listen", { model: "evil;", language: ["es", "en"], keyterm: ["a", "b"], api_key: "x" }));
    expect(u.searchParams.get("model")).toBe("nova-3");
    expect(u.searchParams.getAll("language")).toEqual(["es"]);
    expect(u.searchParams.getAll("keyterm")).toEqual(["a", "b"]);
    expect(u.searchParams.has("api_key")).toBe(false);
  });
});
