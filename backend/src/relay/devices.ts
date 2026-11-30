import { SignJWT, jwtVerify } from "jose";
import { bearerToken } from "../auth.js";
import type { Config } from "../config.js";
import type { Db } from "../db.js";

export const DEVICE_AUDIENCE = "faithbridge-device";
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export class DeviceAuthError extends Error {
  constructor(message = "unauthorized") {
    super(message);
  }
}

export class DeviceRateLimitError extends Error {
  constructor() {
    super("rate_limited");
  }
}

export interface DeviceUsage {
  day: string;
  sttSeconds: number;
  translationChars: number;
  sttLimitSeconds: number;
  translationLimitChars: number;
}

/**
 * Dispositivos de Faith Bridge 2.0 sin cuenta.
 * - register(): crea un dispositivo y firma un token HS256 (sub = id del dispositivo).
 * - verify(): valida el token y que el dispositivo no esté revocado (caché de 60 s).
 * - Límites diarios por dispositivo de segundos de voz y caracteres traducidos.
 * - Límite de altas por IP y hora, para que no se creen dispositivos sin fin.
 */
export class DeviceService {
  private readonly key: Uint8Array;
  private readonly registrations = new Map<string, number[]>();
  private readonly statusCache = new Map<string, { ok: boolean; at: number }>();
  /** Dispositivos que agotaron la voz hoy: se rechazan al instante, aunque el uso aún no esté guardado. */
  private readonly sttExhausted = new Map<string, string>();

  constructor(
    private readonly db: Db,
    private readonly cfg: Config,
    private readonly now: () => number = () => Date.now(),
  ) {
    if (!cfg.DEVICE_TOKEN_SECRET) throw new Error("DEVICE_TOKEN_SECRET is required for the relay");
    this.key = new TextEncoder().encode(cfg.DEVICE_TOKEN_SECRET);
  }

  async register(ip: string, info: { platform?: string; appVersion?: string }): Promise<{ token: string; deviceId: string; expiresAt: string }> {
    this.checkRegistrationRate(ip);
    const platform = (info.platform ?? "android").slice(0, 20);
    const appVersion = info.appVersion ? info.appVersion.slice(0, 40) : null;
    const r = await this.db.query<{ id: string }>(
      "insert into public.relay_devices (platform, app_version) values ($1, $2) returning id",
      [platform, appVersion],
    );
    const deviceId = r.rows[0]!.id;
    const expires = new Date(this.now() + this.cfg.DEVICE_TOKEN_DAYS * 86400_000);
    const token = await new SignJWT({ typ: "device" })
      .setProtectedHeader({ alg: "HS256" })
      .setSubject(deviceId)
      .setAudience(DEVICE_AUDIENCE)
      .setIssuedAt(Math.floor(this.now() / 1000))
      .setExpirationTime(Math.floor(expires.getTime() / 1000))
      .sign(this.key);
    return { token, deviceId, expiresAt: expires.toISOString() };
  }

  /** Devuelve el id del dispositivo o lanza DeviceAuthError. */
  async verify(authorization: string | undefined): Promise<string> {
    const token = bearerToken(authorization);
    if (!token) throw new DeviceAuthError("missing_token");
    let sub: string | undefined;
    try {
      const { payload } = await jwtVerify(token, this.key, {
        audience: DEVICE_AUDIENCE,
        algorithms: ["HS256"],
        currentDate: new Date(this.now()),
      });
      sub = payload.sub;
    } catch {
      throw new DeviceAuthError("invalid_token");
    }
    if (!sub || !UUID_RE.test(sub)) throw new DeviceAuthError("invalid_subject");

    const cached = this.statusCache.get(sub);
    if (cached && this.now() - cached.at < 60_000) {
      if (!cached.ok) throw new DeviceAuthError("revoked");
      return sub;
    }
    const r = await this.db.query<{ revoked_at: Date | null }>(
      "update public.relay_devices set last_seen_at = now() where id = $1 returning revoked_at",
      [sub],
    );
    const ok = r.rowCount === 1 && r.rows[0]!.revoked_at === null;
    this.statusCache.set(sub, { ok, at: this.now() });
    if (!ok) throw new DeviceAuthError("revoked");
    return sub;
  }

  async revoke(deviceId: string): Promise<void> {
    await this.db.query("update public.relay_devices set revoked_at = now() where id = $1", [deviceId]);
    this.statusCache.delete(deviceId);
  }

  async usage(deviceId: string): Promise<DeviceUsage> {
    const r = await this.db.query<{ day: string; stt_seconds: string; translation_chars: string }>(
      `select to_char(d.day, 'YYYY-MM-DD') as day, coalesce(u.stt_seconds, 0) as stt_seconds, coalesce(u.translation_chars, 0) as translation_chars
       from (select (now() at time zone 'utc')::date as day) d
       left join public.relay_usage u on u.device_id = $1 and u.day = d.day`,
      [deviceId],
    );
    const row = r.rows[0]!;
    return {
      day: row.day,
      sttSeconds: Number(row.stt_seconds),
      translationChars: Number(row.translation_chars),
      sttLimitSeconds: this.cfg.DEVICE_DAILY_STT_SECONDS,
      translationLimitChars: this.cfg.DEVICE_DAILY_TRANSLATION_CHARS,
    };
  }

  markSttExhausted(deviceId: string): void {
    this.sttExhausted.set(deviceId, this.today());
    if (this.sttExhausted.size > 10_000) {
      const today = this.today();
      for (const [k, d] of this.sttExhausted) if (d !== today) this.sttExhausted.delete(k);
    }
  }

  async remainingSttSeconds(deviceId: string): Promise<number> {
    if (this.sttExhausted.get(deviceId) === this.today()) return 0;
    const u = await this.usage(deviceId);
    return Math.max(0, u.sttLimitSeconds - u.sttSeconds);
  }

  async remainingTranslationChars(deviceId: string): Promise<number> {
    const u = await this.usage(deviceId);
    return Math.max(0, u.translationLimitChars - u.translationChars);
  }

  async addUsage(deviceId: string, sttSeconds: number, translationChars: number): Promise<void> {
    if (sttSeconds <= 0 && translationChars <= 0) return;
    await this.db.query(
      `insert into public.relay_usage (device_id, day, stt_seconds, translation_chars)
       values ($1, (now() at time zone 'utc')::date, $2, $3)
       on conflict (device_id, day) do update set
         stt_seconds = public.relay_usage.stt_seconds + excluded.stt_seconds,
         translation_chars = public.relay_usage.translation_chars + excluded.translation_chars`,
      [deviceId, sttSeconds, Math.round(translationChars)],
    );
  }

  private today(): string {
    return new Date(this.now()).toISOString().slice(0, 10);
  }

  private checkRegistrationRate(ip: string): void {
    const now = this.now();
    const windowStart = now - 3600_000;
    const recent = (this.registrations.get(ip) ?? []).filter((t) => t > windowStart);
    if (recent.length >= this.cfg.DEVICE_REGISTRATIONS_PER_HOUR) throw new DeviceRateLimitError();
    recent.push(now);
    this.registrations.set(ip, recent);
    if (this.registrations.size > 10_000) {
      for (const [k, v] of this.registrations) if (!v.some((t) => t > windowStart)) this.registrations.delete(k);
    }
  }
}
