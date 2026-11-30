import type { FastifyBaseLogger } from "fastify";
import type { TokenVerifier } from "./auth.js";
import type { ChurchRegistry } from "./church/registry.js";
import type { RevenueCatClient } from "./billing/revenuecat.js";
import type { Config } from "./config.js";
import type { Db } from "./db.js";
import type { SessionRegistry } from "./live/session.js";
import type { OpsGuard } from "./ops/guard.js";
import type { SttProvider } from "./providers/stt/types.js";
import type { Translator } from "./providers/translation/types.js";
import type { QuotaService } from "./quota/quota.js";
import type { DeviceService } from "./relay/devices.js";
import type { GoogleStreamFactory } from "./relay/google.js";
import type { Streamer, TranslationProvider } from "./relay/translate/streamers.js";

/** Relé v2 de la app nativa (presente solo con RELAY_ENABLED). */
export interface RelayContext {
  devices: DeviceService;
  google?: GoogleStreamFactory;
  /** Traductores por streaming disponibles (solo los que tienen clave configurada). */
  streamers?: Partial<Record<TranslationProvider, Streamer>>;
  meterFlushMs?: number;
}

/** Dependencias compartidas (inyectables en pruebas). */
export interface AppContext {
  cfg: Config;
  db: Db;
  log: FastifyBaseLogger;
  verifyToken: TokenVerifier;
  stt: SttProvider;
  translator: Translator;
  revenuecat: RevenueCatClient;
  quota: QuotaService;
  guard: OpsGuard;
  registry: SessionRegistry;
  church: ChurchRegistry;
  /** Eliminación de la cuenta en el proveedor de autenticación. */
  deleteAuthUser: (userId: string) => Promise<void>;
  relay?: RelayContext;
  liveFlushIntervalMs?: number;
  sttRetryDelaysMs?: number[];
}
