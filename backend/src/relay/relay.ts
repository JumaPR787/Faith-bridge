import type { FastifyBaseLogger } from "fastify";
import WebSocket, { type RawData } from "ws";
import type { MeterStop, UsageMeter } from "./meter.js";

/** Cierre por límites del relé (la app los distingue de un corte de red). */
export const CLOSE_QUOTA = 4002;
export const CLOSE_BUDGET = 4003;
export const CLOSE_UPSTREAM = 4010;

const MAX_PENDING_BYTES = 1024 * 1024;

export interface RelaySpec {
  provider: string;
  upstreamUrl: string;
  upstreamHeaders: Record<string, string>;
  /** Segundos de audio que representa un mensaje binario del cliente (0 si no se aceptan binarios). */
  binaryAudioSeconds: ((bytes: number) => number) | null;
  /**
   * Filtra un mensaje de texto del cliente. Devuelve el texto a reenviar (o null para
   * descartarlo) y los segundos de audio que contiene.
   */
  filterClientText: (text: string) => { forward: string | null; audioSeconds: number };
}

export function sendError(socket: WebSocket, code: string, extra: Record<string, unknown> = {}): void {
  if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify({ type: "fb_error", code, ...extra }));
}

function safeCloseCode(code: number): number {
  return code >= 1000 && code <= 4999 && code !== 1005 && code !== 1006 && code !== 1015 ? code : 1011;
}

/**
 * Relé transparente cliente ⇄ proveedor:
 * - Abre el WebSocket del proveedor con la clave del servidor.
 * - Guarda en cola lo que el cliente envía mientras el proveedor conecta.
 * - Reenvía binarios (audio) y solo los mensajes de texto permitidos.
 * - Devuelve al cliente todo lo que responde el proveedor.
 * - Mide el audio y corta al agotarse la cuota diaria o el presupuesto.
 */
export function relay(
  client: WebSocket,
  spec: RelaySpec,
  meter: UsageMeter,
  log: FastifyBaseLogger,
  onEnd: () => void,
): { stop: (reason: MeterStop) => void } {
  const upstream = new WebSocket(spec.upstreamUrl, { headers: spec.upstreamHeaders, handshakeTimeout: 10_000 });
  const pending: Array<{ data: RawData | string; binary: boolean }> = [];
  let pendingBytes = 0;
  let ended = false;

  const finish = () => {
    if (ended) return;
    ended = true;
    clearInterval(heartbeat);
    void meter.close().finally(onEnd);
  };

  const stop = (reason: MeterStop) => {
    sendError(client, reason);
    client.close(reason === "quota_exhausted" ? CLOSE_QUOTA : CLOSE_BUDGET, reason);
    if (upstream.readyState === WebSocket.OPEN || upstream.readyState === WebSocket.CONNECTING) upstream.terminate();
  };

  const forward = (data: RawData | string, binary: boolean) => {
    if (upstream.readyState === WebSocket.OPEN) {
      upstream.send(data, { binary });
    } else if (upstream.readyState === WebSocket.CONNECTING) {
      const size = typeof data === "string" ? data.length : Buffer.isBuffer(data) ? data.length : 0;
      pendingBytes += size;
      if (pendingBytes > MAX_PENDING_BYTES) {
        sendError(client, "upstream_slow");
        client.close(1013, "upstream_slow");
        upstream.terminate();
        return;
      }
      pending.push({ data, binary });
    }
  };

  client.on("message", (data, isBinary) => {
    if (isBinary) {
      if (!spec.binaryAudioSeconds) return;
      const bytes = Buffer.isBuffer(data) ? data.length : Array.isArray(data) ? data.reduce((n, b) => n + b.length, 0) : data.byteLength;
      meter.add(spec.binaryAudioSeconds(bytes));
      forward(data, true);
      return;
    }
    const text = data.toString();
    const { forward: out, audioSeconds } = spec.filterClientText(text);
    if (audioSeconds > 0) meter.add(audioSeconds);
    if (out !== null) forward(out, false);
  });

  upstream.on("open", () => {
    for (const m of pending.splice(0)) upstream.send(m.data, { binary: m.binary });
    pendingBytes = 0;
  });

  upstream.on("message", (data, isBinary) => {
    if (client.readyState === WebSocket.OPEN) client.send(data, { binary: isBinary });
  });

  upstream.on("unexpected-response", (_req, res) => {
    log.warn({ provider: spec.provider, status: res.statusCode }, "relay upstream rejected connection");
    sendError(client, "upstream_rejected", { status: res.statusCode ?? 0 });
    client.close(CLOSE_UPSTREAM, "upstream_rejected");
    upstream.terminate();
  });

  upstream.on("error", (err) => {
    log.warn({ provider: spec.provider, err: err.message.slice(0, 120) }, "relay upstream error");
    sendError(client, "upstream_error");
    if (client.readyState === WebSocket.OPEN) client.close(CLOSE_UPSTREAM, "upstream_error");
  });

  upstream.on("close", (code, reason) => {
    if (client.readyState === WebSocket.OPEN) client.close(safeCloseCode(code), reason.toString().slice(0, 120));
    finish();
  });

  client.on("close", () => {
    if (upstream.readyState === WebSocket.OPEN) upstream.close(1000);
    else if (upstream.readyState === WebSocket.CONNECTING) upstream.terminate();
    finish();
  });

  client.on("error", () => client.terminate());

  // Mantiene viva la conexión a través de proxies y balanceadores.
  const heartbeat = setInterval(() => {
    if (client.readyState === WebSocket.OPEN) client.ping();
  }, 20_000);
  heartbeat.unref();

  return { stop };
}
