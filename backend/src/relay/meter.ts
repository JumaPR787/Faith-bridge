import type { FastifyBaseLogger } from "fastify";
import type { OpsGuard } from "../ops/guard.js";
import type { DeviceService } from "./devices.js";

export type MeterStop = "quota_exhausted" | "daily_budget_reached";

/**
 * Mide los segundos de audio que pasan por el relé y los guarda cada pocos segundos:
 * uso del dispositivo (límite diario) y gasto estimado global (límite de presupuesto).
 */
export class UsageMeter {
  private pendingSeconds = 0;
  private usedSeconds = 0;
  private timer: NodeJS.Timeout | null = null;
  private stopped = false;
  private flushing: Promise<void> = Promise.resolve();

  constructor(
    private readonly devices: DeviceService,
    private readonly guard: OpsGuard,
    private readonly log: FastifyBaseLogger,
    private readonly deviceId: string,
    private readonly provider: string,
    private readonly usdPerMinute: number,
    private remainingSeconds: number,
    private readonly onStop: (reason: MeterStop) => void,
    flushIntervalMs = 5000,
  ) {
    this.timer = setInterval(() => void this.flush(), flushIntervalMs);
    this.timer.unref();
  }

  /** Suma audio; si se agota el límite diario avisa al momento, sin esperar al guardado. */
  add(seconds: number): void {
    if (this.stopped || seconds <= 0) return;
    this.pendingSeconds += seconds;
    this.usedSeconds += seconds;
    if (this.usedSeconds >= this.remainingSeconds) this.stop("quota_exhausted");
  }

  get totalSeconds(): number {
    return this.usedSeconds;
  }

  flush(): Promise<void> {
    this.flushing = this.flushing.then(async () => {
      const seconds = this.pendingSeconds;
      this.pendingSeconds = 0;
      if (seconds <= 0) return;
      try {
        await this.devices.addUsage(this.deviceId, seconds, 0);
        await this.guard.addSpend(this.provider, seconds, (seconds / 60) * this.usdPerMinute);
        if (!this.stopped && (await this.guard.budgetReached())) this.stop("daily_budget_reached");
      } catch (err) {
        this.pendingSeconds += seconds;
        this.log.warn({ err: err instanceof Error ? err.message.slice(0, 120) : "unknown" }, "relay usage flush failed");
      }
    });
    return this.flushing;
  }

  async close(): Promise<void> {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
    await this.flush();
  }

  private stop(reason: MeterStop): void {
    if (this.stopped) return;
    this.stopped = true;
    if (reason === "quota_exhausted") this.devices.markSttExhausted(this.deviceId);
    this.onStop(reason);
  }
}
