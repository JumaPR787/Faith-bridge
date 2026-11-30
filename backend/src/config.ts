import { z } from "zod";

/**
 * Configuración por entorno (development | test | staging | production).
 * Todos los secretos viven SOLO en el servidor. La app móvil nunca recibe
 * claves de Deepgram, Anthropic, RevenueCat ni la service key de Supabase.
 */
const boolFromString = z
  .enum(["true", "false", "1", "0"])
  .transform((v) => v === "true" || v === "1");

const EnvSchema = z.object({
  APP_ENV: z.enum(["development", "test", "staging", "production"]).default("development"),
  PORT: z.coerce.number().int().default(8080),
  HOST: z.string().default("0.0.0.0"),
  LOG_LEVEL: z.enum(["fatal", "error", "warn", "info", "debug", "trace"]).default("info"),

  DATABASE_URL: z.string().min(1),

  // Autenticación (Supabase Auth). En producción: JWKS. En dev/test: secreto HS256.
  SUPABASE_URL: z.string().url().optional(),
  SUPABASE_JWKS_URL: z.string().url().optional(),
  SUPABASE_JWT_SECRET: z.string().min(16).optional(),
  SUPABASE_JWT_AUDIENCE: z.string().default("authenticated"),
  SUPABASE_SERVICE_ROLE_KEY: z.string().optional(),

  // Proveedores. "fake" = adaptadores simulados (solo dev/test, claramente marcados).
  STT_PROVIDER: z.enum(["deepgram", "fake"]).default("deepgram"),
  DEEPGRAM_API_KEY: z.string().optional(),
  DEEPGRAM_MODEL: z.string().default("nova-3"),
  DEEPGRAM_KEYTERMS_ENABLED: boolFromString.default(true),
  TRANSLATION_PROVIDER: z.enum(["anthropic", "fake"]).default("anthropic"),
  ANTHROPIC_API_KEY: z.string().optional(),
  // Modelo de traducción elegido por el dueño del producto (ver docs/costos.md §4).
  TRANSLATION_MODEL: z.string().default("claude-haiku-5-5"),
  TRANSLATION_TIMEOUT_MS: z.coerce.number().int().default(15000),
  TRANSLATION_CONTEXT_SEGMENTS: z.coerce.number().int().min(0).max(6).default(3),

  // Suscripciones (RevenueCat).
  REVENUECAT_SECRET_API_KEY: z.string().optional(),
  REVENUECAT_WEBHOOK_AUTH: z.string().optional(),
  REVENUECAT_ENTITLEMENT_PERSONAL: z.string().default("personal"),
  REVENUECAT_ENTITLEMENT_CHURCH: z.string().default("church"),
  SANDBOX_PURCHASES: z.enum(["allow", "deny"]).default("allow"),

  // Cuotas (segundos). El servidor es la única fuente de verdad.
  QUOTA_PERSONAL_SECONDS: z.coerce.number().int().default(300 * 60),
  QUOTA_TRIAL_SECONDS: z.coerce.number().int().default(120 * 60),
  QUOTA_CHURCH_SECONDS: z.coerce.number().int().default(600 * 60),
  TEXT_CHARS_PER_QUOTA_MINUTE: z.coerce.number().int().default(1000),
  TEXT_MAX_CHARS: z.coerce.number().int().default(20000),

  // Protección contra abuso / límites operativos.
  MAX_SESSION_SECONDS: z.coerce.number().int().default(3 * 60 * 60),
  SESSION_STARTS_PER_HOUR: z.coerce.number().int().default(12),
  RESUME_GRACE_SECONDS: z.coerce.number().int().default(60),
  PAUSE_IDLE_CLOSE_SECONDS: z.coerce.number().int().default(600),

  // Tarifas usadas para estimar gasto (USD). Actualizar al cambiar contratos.
  // Nova-3 streaming (0.0077) + keyterms (0.0013, cifra de terceros sin verificar).
  COST_STT_USD_PER_MIN: z.coerce.number().default(0.009),
  COST_TRANSLATION_INPUT_USD_PER_MTOK: z.coerce.number().default(0.1),
  COST_TRANSLATION_OUTPUT_USD_PER_MTOK: z.coerce.number().default(0.5),
  ALERT_WEBHOOK_URL: z.string().url().optional(),
  // Modo iglesia (fase 2). Se habilita además con app_config.church_mode_enabled.
  LISTENER_TOKEN_SECRET: z.string().min(32).optional(),
  // Base de los enlaces universales para unirse (p. ej. https://tudominio.com/j). Sin ella, el QR usa «FAITHBRIDGE:».
  JOIN_LINK_BASE: z.string().url().optional(),
  CHURCH_MAX_LISTENERS: z.coerce.number().int().min(1).max(500).default(30),
  CHURCH_JOIN_HOURS: z.coerce.number().int().min(1).max(24).default(6),
  JOIN_ATTEMPTS_PER_MINUTE: z.coerce.number().int().min(1).default(10),
  // Purga de retención programada dentro del servidor (0 = desactivada).
  PURGE_INTERVAL_HOURS: z.coerce.number().min(0).default(6),

  // ── Relé v2 para la app nativa Faith Bridge 2.0 (sin cuenta, clave por dispositivo) ──
  // La app abre el WebSocket del proveedor a través del servidor; las claves no salen de aquí.
  RELAY_ENABLED: boolFromString.default(false),
  DEVICE_TOKEN_SECRET: z.string().min(32).optional(),
  DEVICE_TOKEN_DAYS: z.coerce.number().int().min(1).max(3650).default(180),
  DEVICE_DAILY_STT_SECONDS: z.coerce.number().int().min(0).default(4 * 3600),
  DEVICE_DAILY_TRANSLATION_CHARS: z.coerce.number().int().min(0).default(400_000),
  DEVICE_REGISTRATIONS_PER_HOUR: z.coerce.number().int().min(1).default(5),
  RELAY_MAX_CONNECTIONS_PER_DEVICE: z.coerce.number().int().min(1).default(3),
  DEEPGRAM_WS_URL: z.string().url().default("wss://api.deepgram.com/v1/listen"),
  OPENAI_API_KEY: z.string().optional(),
  OPENAI_REALTIME_URL: z.string().url().default("wss://api.openai.com/v1/realtime"),
  OPENAI_TRANSCRIBE_MODELS: z.string().default("gpt-4o-transcribe,gpt-4o-mini-transcribe,whisper-1"),
  GOOGLE_CLOUD_PROJECT: z.string().optional(),
  GOOGLE_CLOUD_LOCATION: z.string().default("global"),
  GOOGLE_STT_MODEL: z.string().default("long"),
  // JSON completo de la cuenta de servicio (secreto). Sin él se usan las credenciales por defecto de Google.
  GOOGLE_CREDENTIALS_JSON: z.string().optional(),
  // Traducción por streaming del relé v2 (Claude usa ANTHROPIC_API_KEY y TRANSLATION_MODEL).
  GEMINI_API_KEY: z.string().optional(),
  GEMINI_MODEL: z.string().default("gemini-2.5-flash"),
  GEMINI_BASE_URL: z.string().url().default("https://generativelanguage.googleapis.com"),
  OPENAI_TRANSLATION_MODEL: z.string().default("gpt-4o-mini"),
  OPENAI_BASE_URL: z.string().url().default("https://api.openai.com"),
  ANTHROPIC_BASE_URL: z.string().url().optional(),
  RELAY_TRANSLATION_MAX_INFLIGHT: z.coerce.number().int().min(1).max(16).default(4),
  // Tarifas estimadas (USD por millón de tokens) para el límite de gasto.
  COST_GEMINI_INPUT_USD_PER_MTOK: z.coerce.number().default(0.3),
  COST_GEMINI_OUTPUT_USD_PER_MTOK: z.coerce.number().default(2.5),
  COST_OPENAI_INPUT_USD_PER_MTOK: z.coerce.number().default(0.15),
  COST_OPENAI_OUTPUT_USD_PER_MTOK: z.coerce.number().default(0.6),
  COST_OPENAI_STT_USD_PER_MIN: z.coerce.number().default(0.006),
  COST_GOOGLE_STT_USD_PER_MIN: z.coerce.number().default(0.016),
});

export type Config = z.infer<typeof EnvSchema>;

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const parsed = EnvSchema.safeParse(env);
  if (!parsed.success) {
    // Nunca imprimir valores: solo nombres de variables con error.
    const names = parsed.error.issues.map((i) => i.path.join(".")).join(", ");
    throw new Error(`Invalid configuration for: ${names}`);
  }
  const cfg = parsed.data;
  assertProductionSafety(cfg);
  return cfg;
}

function assertProductionSafety(cfg: Config): void {
  if (cfg.RELAY_ENABLED && !cfg.DEVICE_TOKEN_SECRET) {
    throw new Error("Unsafe configuration: RELAY_ENABLED requires DEVICE_TOKEN_SECRET (>=32 chars)");
  }
  const strict = cfg.APP_ENV === "production" || cfg.APP_ENV === "staging";
  if (!strict) return;
  const missing: string[] = [];
  if (cfg.STT_PROVIDER === "fake") missing.push("STT_PROVIDER must not be fake");
  if (cfg.TRANSLATION_PROVIDER === "fake") missing.push("TRANSLATION_PROVIDER must not be fake");
  if (!cfg.SUPABASE_JWKS_URL) missing.push("SUPABASE_JWKS_URL");
  if (cfg.SUPABASE_JWT_SECRET && cfg.APP_ENV === "production") missing.push("SUPABASE_JWT_SECRET must not be set in production (use JWKS)");
  if (!cfg.DEEPGRAM_API_KEY) missing.push("DEEPGRAM_API_KEY");
  if (!cfg.ANTHROPIC_API_KEY) missing.push("ANTHROPIC_API_KEY");
  if (!cfg.REVENUECAT_SECRET_API_KEY) missing.push("REVENUECAT_SECRET_API_KEY");
  if (!cfg.REVENUECAT_WEBHOOK_AUTH || cfg.REVENUECAT_WEBHOOK_AUTH.length < 24) missing.push("REVENUECAT_WEBHOOK_AUTH (>=24 chars)");
  if (!cfg.LISTENER_TOKEN_SECRET) missing.push("LISTENER_TOKEN_SECRET (>=32 chars)");
  if (missing.length) throw new Error(`Unsafe ${cfg.APP_ENV} configuration: ${missing.join("; ")}`);
}
