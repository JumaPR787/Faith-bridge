import { loadImage } from "./image";
import { startMusic } from "./music";
import { drawFrame, H, loadFonts, W, type SceneImages } from "./renderer";
import type { Child, Project, Scene, VideoAssets } from "./types";
import { estimateDuration, speechText, splitSentences } from "./utils";

export interface PlayerState {
  playing: boolean;
  ended: boolean;
  recording: boolean;
  sceneIndex: number;
  /** Segundos transcurridos en todo el video (estimado). */
  elapsed: number;
  total: number;
  /** El navegador está hablando con la voz de Santa. */
  speaking: boolean;
}

export type PlayerProject = Pick<Project, "children" | "scenes" | "groupPhoto" | "familyName">;

const FADE = 0.4;
const PREVIEW_T = 4.5;

export class SantaPlayer {
  private ctx: CanvasRenderingContext2D;
  private images: SceneImages = { photos: {} };
  private durations: number[];
  private index = 0;
  private sceneT = 0;
  private endingT = 0;
  private playing = false;
  private ended = false;
  private recording = false;
  private raf = 0;
  private last = 0;
  private lastEmit = 0;
  private destroyed = false;

  private utt: SpeechSynthesisUtterance | null = null;
  private audioEl: HTMLAudioElement | null = null;
  private speechPending = false;
  private speechFrac: number | null = null;

  private voiceOn = true;
  private musicOn = true;
  private subtitlesOn = true;
  private stopMusic: (() => void) | null = null;
  private actx: AudioContext | null = null;
  private recDest: MediaStreamAudioDestinationNode | null = null;

  constructor(
    private canvas: HTMLCanvasElement,
    private project: PlayerProject,
    private assets: VideoAssets,
    private onState: (s: PlayerState) => void,
  ) {
    canvas.width = W;
    canvas.height = H;
    this.ctx = canvas.getContext("2d")!;
    this.durations = project.scenes.map((s) => estimateDuration(s.text));
  }

  async init() {
    await loadFonts();
    const load = async (src?: string) => (src ? loadImage(src).catch(() => undefined) : undefined);
    for (const c of this.project.children) this.images.photos[c.id] = await load(c.photo);
    this.images.group = await load(this.project.groupPhoto);
    this.render();
    this.emit(true);
  }

  // ── controles ──
  play() {
    if (this.destroyed) return;
    if (this.ended) this.seek(0, false);
    if (this.playing) return;
    this.playing = true;
    this.beginScene(this.index, false);
    this.startLoop();
    if (this.musicOn && !this.recording) this.ensureMusic();
    this.emit(true);
  }

  pause() {
    this.playing = false;
    this.stopSpeech();
    this.stopMusicNow();
    this.emit(true);
  }

  seek(index: number, autoplay = true) {
    this.index = Math.max(0, Math.min(this.project.scenes.length - 1, index));
    this.sceneT = 0;
    this.endingT = 0;
    this.ended = false;
    this.stopSpeech();
    if (this.playing && autoplay) this.beginScene(this.index, false);
    this.render();
    this.emit(true);
  }

  setSubtitles(on: boolean) {
    this.subtitlesOn = on;
    this.render();
  }
  setVoice(on: boolean) {
    this.voiceOn = on;
    if (!on) this.stopSpeech();
  }
  setMusic(on: boolean) {
    this.musicOn = on;
    if (on && this.playing && !this.recording) this.ensureMusic();
    else if (!on && !this.recording) this.stopMusicNow();
  }

  destroy() {
    this.destroyed = true;
    this.playing = false;
    cancelAnimationFrame(this.raf);
    this.stopSpeech();
    this.stopMusicNow();
    this.actx?.close().catch(() => undefined);
  }

  /** Reproduce el video completo en silencio de voz del navegador y lo graba. */
  async record(onProgress: (fraction: number) => void): Promise<{ blob: Blob; ext: "mp4" | "webm"; mime: string }> {
    if (typeof MediaRecorder === "undefined") throw new Error("Este navegador no puede grabar video");
    this.pause();
    this.recording = true;
    this.actx = new AudioContext();
    this.recDest = this.actx.createMediaStreamDestination();
    const candidates = [
      "video/mp4;codecs=avc1.42E01E,mp4a.40.2", // H.264 + AAC: el único MP4 que reproducen WhatsApp y iOS
      "video/webm;codecs=vp9,opus",
      "video/webm;codecs=vp8,opus",
      "video/webm",
    ];
    const mime = candidates.find((m) => MediaRecorder.isTypeSupported(m));
    if (!mime) throw new Error("Formato de grabación no soportado");
    const stream = this.canvas.captureStream(30);
    this.recDest.stream.getAudioTracks().forEach((t) => stream.addTrack(t));
    const rec = new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: 2_500_000 });
    const chunks: Blob[] = [];
    rec.ondataavailable = (e) => e.data.size && chunks.push(e.data);
    const done = new Promise<Blob>((resolve) => {
      rec.onstop = () => resolve(new Blob(chunks, { type: mime.split(";")[0] }));
    });

    this.stopMusic = startMusic(this.actx, [this.recDest, this.actx.destination], 0.06);
    this.index = 0;
    this.sceneT = 0;
    this.endingT = 0;
    this.ended = false;
    this.playing = true;
    this.beginScene(0, true);
    rec.start(250);
    this.startLoop();

    const ticker = setInterval(() => {
      const total = this.durations.reduce((a, b) => a + b, 0);
      onProgress(Math.min(1, this.elapsedTime() / total));
    }, 250);
    await new Promise<void>((resolve) => {
      const check = setInterval(() => {
        if (this.ended || this.destroyed || !this.playing) {
          clearInterval(check);
          resolve();
        }
      }, 120);
    });
    clearInterval(ticker);
    await new Promise((r) => setTimeout(r, 400));
    rec.stop();
    const blob = await done;
    this.stopMusicNow();
    this.recording = false;
    this.actx?.close().catch(() => undefined);
    this.actx = null;
    this.recDest = null;
    onProgress(1);
    this.emit(true);
    return { blob, ext: mime.startsWith("video/mp4") ? "mp4" : "webm", mime: mime.split(";")[0] };
  }

  cancelRecording() {
    if (this.recording) this.playing = false;
  }

  // ── bucle ──
  private startLoop() {
    cancelAnimationFrame(this.raf);
    this.last = performance.now();
    const tick = (now: number) => {
      if (this.destroyed) return;
      const dt = Math.min(0.1, (now - this.last) / 1000);
      this.last = now;
      if (this.playing) this.step(dt);
      this.render();
      this.emit(false);
      if (this.playing) this.raf = requestAnimationFrame(tick);
    };
    this.raf = requestAnimationFrame(tick);
  }

  private step(dt: number) {
    const dur = this.durations[this.index];
    if (this.endingT > 0) {
      this.endingT += dt;
      if (this.endingT >= FADE) this.nextScene();
      return;
    }
    this.sceneT += dt;
    // Si la voz no arranca en 1.5 s, se sigue sin ella.
    const waitingSpeech = this.speechPending && this.sceneT < dur + 14;
    if (this.sceneT >= dur && !waitingSpeech) {
      if (this.index === this.project.scenes.length - 1) {
        this.playing = false;
        this.ended = true;
        this.stopMusicNow();
        this.stopSpeech();
        this.emit(true);
      } else this.endingT = 0.0001;
    }
  }

  private nextScene() {
    this.index++;
    this.sceneT = 0;
    this.endingT = 0;
    this.beginScene(this.index, this.recording);
  }

  private beginScene(i: number, silentVoice: boolean) {
    this.stopSpeech();
    this.speechFrac = null;
    const scene = this.project.scenes[i];
    if (!scene) return;
    const audioUrl = this.assets.audio[scene.id];
    if (audioUrl) return this.playAudio(i, audioUrl);
    if (silentVoice || !this.voiceOn) return;
    this.speak(scene);
  }

  private playAudio(i: number, url: string) {
    const el = new Audio(url);
    this.audioEl = el;
    this.speechPending = true;
    if (this.actx && this.recDest) {
      const src = this.actx.createMediaElementSource(el);
      src.connect(this.actx.destination);
      src.connect(this.recDest);
    }
    el.onloadedmetadata = () => {
      if (isFinite(el.duration)) this.durations[i] = Math.max(this.durations[i], el.duration + 0.7);
    };
    el.ontimeupdate = () => {
      if (el.duration) this.speechFrac = el.currentTime / el.duration;
    };
    el.onended = () => {
      this.speechPending = false;
      this.speechFrac = 1;
    };
    el.onerror = () => {
      this.speechPending = false;
      this.speechFrac = null;
    };
    el.play().catch(() => (this.speechPending = false));
  }

  private speak(scene: Scene) {
    if (typeof speechSynthesis === "undefined") return;
    const u = new SpeechSynthesisUtterance(speechText(scene, this.project.children));
    const code = scene.lang === "es" ? "es" : "en";
    u.lang = scene.lang === "es" ? "es-ES" : "en-US";
    const voices = speechSynthesis.getVoices().filter((v) => v.lang.toLowerCase().startsWith(code));
    const male = voices.find((v) => /jorge|diego|daniel|male|pablo|alex|david|google/i.test(v.name));
    u.voice = male ?? voices[0] ?? null;
    u.pitch = 0.6;
    u.rate = 0.92;
    const startedAt = performance.now();
    this.utt = u;
    this.speechPending = true;
    let started = false;
    u.onstart = () => (started = true);
    u.onboundary = (e) => {
      if (typeof e.charIndex === "number") this.speechFrac = e.charIndex / Math.max(1, u.text.length);
    };
    u.onend = u.onerror = () => {
      if (this.utt === u) {
        this.speechPending = false;
        this.speechFrac = 1;
      }
    };
    speechSynthesis.cancel();
    speechSynthesis.speak(u);
    // Vigilante: sin arranque en 1.5 s => seguir sin voz (sin voces instaladas, bloqueo, etc.).
    setTimeout(() => {
      if (this.utt === u && !started && performance.now() - startedAt > 1400) {
        this.speechPending = false;
        speechSynthesis.cancel();
      }
    }, 1500);
  }

  private stopSpeech() {
    this.speechPending = false;
    this.utt = null;
    if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
    if (this.audioEl) {
      this.audioEl.onended = null;
      this.audioEl.pause();
      this.audioEl = null;
    }
  }

  private ensureMusic() {
    if (this.stopMusic) return;
    this.actx ??= new AudioContext();
    if (this.actx.state === "suspended") void this.actx.resume();
    this.stopMusic = startMusic(this.actx, [this.actx.destination], 0.035);
  }

  private stopMusicNow() {
    this.stopMusic?.();
    this.stopMusic = null;
  }

  // ── dibujo ──
  private currentSubtitle(scene: Scene): string {
    const sentences = splitSentences(scene.text);
    if (sentences.length === 1) return sentences[0];
    const dur = this.durations[this.index];
    const frac = this.speechFrac ?? Math.min(1, this.sceneT / Math.max(1, dur - 0.8));
    const total = sentences.reduce((a, s) => a + s.length, 0);
    let acc = 0;
    for (const s of sentences) {
      acc += s.length;
      if (frac * total <= acc) return s;
    }
    return sentences.at(-1)!;
  }

  private render() {
    const scene = this.project.scenes[this.index];
    if (!scene) return;
    const last = this.index === this.project.scenes.length - 1;
    const live = this.playing || this.recording;
    // En pausa se muestra un fotograma "de portada" con la escena ya montada.
    const t = live || this.ended ? this.sceneT : Math.max(this.sceneT, PREVIEW_T);
    let fade = 0;
    if (live && this.sceneT < FADE) fade = 1 - this.sceneT / FADE;
    if (live && this.endingT > 0 && !last) fade = Math.min(1, this.endingT / FADE);
    drawFrame(this.ctx, {
      scene,
      children: this.project.children as Child[],
      familyName: this.project.familyName,
      t,
      subtitle: this.currentSubtitle(scene),
      speaking: this.playing && this.sceneT > 0.3 && (this.speechPending || (!this.voiceOn && this.sceneT < this.durations[this.index] - 0.6) || this.recording),
      fade,
      images: this.images,
      subtitlesOn: this.subtitlesOn,
    });
  }

  private elapsedTime() {
    let e = 0;
    for (let i = 0; i < this.index; i++) e += this.durations[i];
    return e + Math.min(this.sceneT, this.durations[this.index] ?? 0);
  }

  private emit(force: boolean) {
    const now = performance.now();
    if (!force && now - this.lastEmit < 120) return;
    this.lastEmit = now;
    this.onState({
      playing: this.playing,
      ended: this.ended,
      recording: this.recording,
      sceneIndex: this.index,
      elapsed: this.ended ? this.durations.reduce((a, b) => a + b, 0) : this.elapsedTime(),
      total: this.durations.reduce((a, b) => a + b, 0),
      speaking: this.speechPending,
    });
  }
}
