import { FALLBACK_CLUE } from "./script";
import type { Child, Lang, Scene } from "./types";

export const W = 1280;
export const H = 720;
export const SERIF = '"Playfair Display", Georgia, "Times New Roman", serif';
export const SANS = '"Inter Variable", Inter, system-ui, -apple-system, "Segoe UI", sans-serif';

const GOLD_LIGHT = "#f6dc8a";
const GOLD = "#d4a82f";
const GOLD_DARK = "#8a6414";
const CREAM = "#fbf1d9";
const RED = "#b3242b";

export interface SceneImages {
  photos: Record<string, HTMLImageElement | undefined>;
  group?: HTMLImageElement;
}

export interface FrameState {
  scene: Scene;
  children: Child[];
  familyName: string;
  /** Segundos desde que empezó la escena. */
  t: number;
  subtitle: string;
  speaking: boolean;
  /** 0 = visible, 1 = negro (transiciones). */
  fade: number;
  images: SceneImages;
  subtitlesOn: boolean;
}

const easeOutCubic = (x: number) => 1 - Math.pow(1 - Math.min(1, Math.max(0, x)), 3);
const easeOutBack = (x: number) => {
  const c1 = 1.70158;
  const c3 = c1 + 1;
  const v = Math.min(1, Math.max(0, x));
  return 1 + c3 * Math.pow(v - 1, 3) + c1 * Math.pow(v - 1, 2);
};
const clamp01 = (x: number) => Math.min(1, Math.max(0, x));

// ───────────────────────── fondo estático (cacheado) ─────────────────────────
let bgCache: HTMLCanvasElement | null = null;

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath();
  ctx.roundRect(x, y, w, h, r);
}

function buildBackground(): HTMLCanvasElement {
  const c = document.createElement("canvas");
  c.width = W;
  c.height = H;
  const ctx = c.getContext("2d")!;
  // pared de madera
  const wall = ctx.createLinearGradient(0, 0, 0, 580);
  wall.addColorStop(0, "#47291a");
  wall.addColorStop(1, "#27160d");
  ctx.fillStyle = wall;
  ctx.fillRect(0, 0, W, H);
  for (let x = 0; x < W; x += 86) {
    ctx.fillStyle = "rgba(0,0,0,.28)";
    ctx.fillRect(x, 0, 3, 600);
    ctx.fillStyle = "rgba(255,200,140,.05)";
    ctx.fillRect(x + 3, 0, 2, 600);
  }
  // suelo
  const floor = ctx.createLinearGradient(0, 580, 0, H);
  floor.addColorStop(0, "#6a4326");
  floor.addColorStop(1, "#2c190e");
  ctx.fillStyle = floor;
  ctx.fillRect(0, 580, W, H - 580);
  ctx.fillStyle = "rgba(0,0,0,.35)";
  for (let y = 600; y < H; y += 34) ctx.fillRect(0, y, W, 2);
  ctx.fillStyle = "#1d0f07";
  ctx.fillRect(0, 574, W, 8);

  // ventana nocturna
  const wx = 940, wy = 74, ww = 250, wh = 270;
  ctx.fillStyle = "#2a170c";
  roundRect(ctx, wx - 16, wy - 16, ww + 32, wh + 32, 14);
  ctx.fill();
  const sky = ctx.createLinearGradient(0, wy, 0, wy + wh);
  sky.addColorStop(0, "#0a1b3d");
  sky.addColorStop(1, "#2e4a7d");
  ctx.fillStyle = sky;
  ctx.fillRect(wx, wy, ww, wh);
  ctx.save();
  ctx.beginPath();
  ctx.rect(wx, wy, ww, wh);
  ctx.clip();
  for (let i = 0; i < 40; i++) {
    ctx.fillStyle = `rgba(255,255,240,${0.3 + ((i * 37) % 7) / 10})`;
    ctx.fillRect(wx + ((i * 71) % ww), wy + ((i * 53) % 170), 2, 2);
  }
  ctx.fillStyle = "#fff6d0";
  ctx.beginPath();
  ctx.arc(wx + 185, wy + 62, 26, 0, Math.PI * 2);
  ctx.fill();
  ctx.fillStyle = "#0a1b3d";
  ctx.beginPath();
  ctx.arc(wx + 197, wy + 54, 24, 0, Math.PI * 2);
  ctx.fill();
  // colinas nevadas y pinos
  ctx.fillStyle = "#e9f1fb";
  ctx.beginPath();
  ctx.moveTo(wx, wy + 215);
  ctx.quadraticCurveTo(wx + 90, wy + 170, wx + 170, wy + 215);
  ctx.quadraticCurveTo(wx + 220, wy + 235, wx + ww, wy + 205);
  ctx.lineTo(wx + ww, wy + wh);
  ctx.lineTo(wx, wy + wh);
  ctx.fill();
  for (const [tx, ty, ts] of [[wx + 50, wy + 205, 1], [wx + 95, wy + 195, 0.8], [wx + 205, wy + 210, 1.1]]) {
    ctx.fillStyle = "#1b4d33";
    for (let k = 0; k < 3; k++) {
      ctx.beginPath();
      ctx.moveTo(tx, ty - 60 * ts + k * 18 * ts);
      ctx.lineTo(tx - (20 + k * 9) * ts, ty - 28 * ts + k * 18 * ts);
      ctx.lineTo(tx + (20 + k * 9) * ts, ty - 28 * ts + k * 18 * ts);
      ctx.fill();
    }
    ctx.fillStyle = "#fff";
    ctx.beginPath();
    ctx.arc(tx, ty - 60 * ts, 3, 0, 7);
    ctx.fill();
  }
  ctx.restore();
  ctx.fillStyle = "#2a170c";
  ctx.fillRect(wx + ww / 2 - 6, wy, 12, wh);
  ctx.fillRect(wx, wy + wh / 2 - 6, ww, 12);
  ctx.fillStyle = "#4a2d1a";
  ctx.fillRect(wx - 24, wy + wh + 14, ww + 48, 14);

  // estantería con juguetes
  ctx.fillStyle = "#5a3820";
  ctx.fillRect(40, 232, 290, 16);
  ctx.fillStyle = "#2a170c";
  ctx.fillRect(40, 248, 290, 5);
  const blocks: [number, string, string][] = [[60, "#c0392b", "A"], [112, "#2e86c1", "B"], [164, "#27ae60", "C"]];
  blocks.forEach(([bx, col, ch], i) => {
    ctx.fillStyle = col;
    ctx.fillRect(bx, 188 - (i % 2) * 0, 44, 44);
    ctx.fillStyle = "#fff";
    ctx.font = `700 26px ${SERIF}`;
    ctx.textAlign = "center";
    ctx.fillText(ch, bx + 22, 220);
  });
  ctx.fillStyle = "#c0392b";
  ctx.beginPath();
  ctx.arc(262, 208, 24, 0, 7);
  ctx.fill();
  ctx.fillStyle = "#fff";
  ctx.fillRect(238, 204, 48, 6);
  ctx.fillStyle = "#8d5a2b";
  ctx.beginPath();
  ctx.arc(305, 214, 16, 0, 7);
  ctx.arc(305, 190, 11, 0, 7);
  ctx.fill();
  ctx.textAlign = "left";

  // guirnalda
  ctx.lineWidth = 12;
  ctx.strokeStyle = "#1f5e3d";
  ctx.lineCap = "round";
  ctx.beginPath();
  for (let x = -10; x <= W + 10; x += 8) {
    const y = 18 + Math.abs(Math.sin((x / W) * Math.PI * 4)) * 34;
    if (x === -10) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.stroke();
  ctx.lineWidth = 3;
  ctx.strokeStyle = "#2f8a5b";
  ctx.stroke();
  for (let x = 20; x < W; x += 61) {
    const y = 18 + Math.abs(Math.sin((x / W) * Math.PI * 4)) * 34;
    ctx.fillStyle = RED;
    ctx.beginPath();
    ctx.arc(x, y + 8, 5, 0, 7);
    ctx.fill();
  }

  // viñeta
  const vg = ctx.createRadialGradient(W / 2, H / 2, 280, W / 2, H / 2, 820);
  vg.addColorStop(0, "rgba(0,0,0,0)");
  vg.addColorStop(1, "rgba(0,0,0,.55)");
  ctx.fillStyle = vg;
  ctx.fillRect(0, 0, W, H);
  return c;
}

function drawLights(ctx: CanvasRenderingContext2D, t: number) {
  const colors = ["#ff5252", "#ffd54f", "#69f0ae", "#64b5f6"];
  for (let i = 0, x = 40; x < W; x += 61, i++) {
    const y = 18 + Math.abs(Math.sin((x / W) * Math.PI * 4)) * 34 + 14;
    const on = 0.55 + 0.45 * Math.sin(t * 3 + i * 1.7);
    const col = colors[i % 4];
    const g = ctx.createRadialGradient(x, y, 0, x, y, 22);
    g.addColorStop(0, col);
    g.addColorStop(1, "transparent");
    ctx.globalAlpha = on * 0.55;
    ctx.fillStyle = g;
    ctx.fillRect(x - 22, y - 22, 44, 44);
    ctx.globalAlpha = 0.5 + on * 0.5;
    ctx.fillStyle = col;
    ctx.beginPath();
    ctx.ellipse(x, y, 5, 7, 0, 0, 7);
    ctx.fill();
  }
  ctx.globalAlpha = 1;
}

function drawSnow(ctx: CanvasRenderingContext2D, t: number, count: number) {
  ctx.fillStyle = "#fff";
  for (let k = 0; k < count; k++) {
    const speed = 28 + (k % 5) * 14;
    const x = ((k * 97.3) % W) + Math.sin(t * 0.8 + k) * 22;
    const y = ((t * speed + k * 53) % (H + 20)) - 10;
    ctx.globalAlpha = 0.45 + (k % 4) * 0.15;
    ctx.beginPath();
    ctx.arc(x, y, 1.4 + (k % 4) * 0.8, 0, 7);
    ctx.fill();
  }
  ctx.globalAlpha = 1;
}

// ───────────────────────── Santa ─────────────────────────
function drawSanta(ctx: CanvasRenderingContext2D, cx: number, baseY: number, s: number, t: number, talk: boolean, wave: boolean) {
  const mouth = talk ? (0.5 + 0.5 * Math.sin(t * 13)) * (0.55 + 0.45 * Math.sin(t * 4.7 + 1)) : 0;
  const blink = Math.sin(t * 1.3) > 0.97 ? 0.1 : 1;
  const bob = Math.sin(t * 2) * 3;
  ctx.save();
  ctx.translate(cx, baseY + bob);
  ctx.scale(s, s);

  // sombra
  ctx.fillStyle = "rgba(0,0,0,.28)";
  ctx.beginPath();
  ctx.ellipse(0, 4, 200, 26, 0, 0, 7);
  ctx.fill();

  // cuerpo
  const coat = ctx.createLinearGradient(-160, 0, 160, 0);
  coat.addColorStop(0, "#8f1a20");
  coat.addColorStop(0.5, "#c62d35");
  coat.addColorStop(1, "#8f1a20");
  ctx.fillStyle = coat;
  ctx.beginPath();
  ctx.moveTo(-170, 0);
  ctx.bezierCurveTo(-190, -120, -140, -230, -70, -250);
  ctx.lineTo(70, -250);
  ctx.bezierCurveTo(140, -230, 190, -120, 170, 0);
  ctx.closePath();
  ctx.fill();
  // piel blanca
  ctx.fillStyle = "#fff";
  roundRect(ctx, -172, -34, 344, 34, 16);
  ctx.fill();
  roundRect(ctx, -14, -250, 28, 218, 12);
  ctx.fill();
  // cinturón
  ctx.fillStyle = "#1c1210";
  ctx.fillRect(-166, -118, 332, 36);
  ctx.fillStyle = GOLD;
  roundRect(ctx, -28, -124, 56, 48, 8);
  ctx.fill();
  ctx.fillStyle = "#1c1210";
  roundRect(ctx, -16, -112, 32, 24, 4);
  ctx.fill();

  // brazo izquierdo (de Santa)
  ctx.fillStyle = "#a81f26";
  ctx.beginPath();
  ctx.ellipse(-150, -150, 38, 92, 0.25, 0, 7);
  ctx.fill();
  ctx.fillStyle = "#fff";
  ctx.beginPath();
  ctx.arc(-170, -66, 30, 0, 7);
  ctx.fill();
  // brazo derecho (saluda)
  ctx.save();
  ctx.translate(140, -210);
  ctx.rotate(wave ? -2.3 + Math.sin(t * 4.5) * 0.22 : -0.35);
  ctx.fillStyle = "#a81f26";
  ctx.beginPath();
  ctx.ellipse(0, 70, 36, 90, 0, 0, 7);
  ctx.fill();
  ctx.fillStyle = "#fff";
  ctx.beginPath();
  ctx.arc(0, 158, 30, 0, 7);
  ctx.fill();
  ctx.restore();

  // cabeza
  ctx.fillStyle = "#f2c6a0";
  ctx.beginPath();
  ctx.ellipse(0, -310, 74, 82, 0, 0, 7);
  ctx.fill();
  ctx.fillStyle = "rgba(255,120,120,.35)";
  ctx.beginPath();
  ctx.arc(-46, -290, 17, 0, 7);
  ctx.arc(46, -290, 17, 0, 7);
  ctx.fill();
  // boca (detrás del bigote)
  ctx.fillStyle = "#6e1a1f";
  ctx.beginPath();
  ctx.ellipse(0, -256, 20 + mouth * 6, 5 + mouth * 20, 0, 0, 7);
  ctx.fill();
  if (mouth > 0.35) {
    ctx.fillStyle = "#e85d6a";
    ctx.beginPath();
    ctx.ellipse(0, -248 + mouth * 6, 11, 5 + mouth * 3, 0, 0, 7);
    ctx.fill();
  }
  // barba
  ctx.fillStyle = "#fff";
  ctx.beginPath();
  ctx.moveTo(-82, -318);
  ctx.bezierCurveTo(-110, -230, -70, -150 - mouth * 8, 0, -140 - mouth * 14);
  ctx.bezierCurveTo(70, -150 - mouth * 8, 110, -230, 82, -318);
  ctx.bezierCurveTo(62, -272, 36, -266, 0, -272);
  ctx.bezierCurveTo(-36, -266, -62, -272, -82, -318);
  ctx.fill();
  ctx.strokeStyle = "rgba(0,0,0,.06)";
  ctx.lineWidth = 2;
  for (let i = -3; i <= 3; i++) {
    ctx.beginPath();
    ctx.moveTo(i * 20, -230);
    ctx.quadraticCurveTo(i * 24, -190, i * 16, -158);
    ctx.stroke();
  }
  // bigote
  ctx.fillStyle = "#fff";
  for (const sx of [-1, 1]) {
    ctx.save();
    ctx.translate(sx * 28, -278);
    ctx.rotate(sx * -0.28);
    ctx.beginPath();
    ctx.ellipse(0, 0, 36, 17, 0, 0, 7);
    ctx.fill();
    ctx.restore();
  }
  // nariz
  ctx.fillStyle = "#e8a283";
  ctx.beginPath();
  ctx.ellipse(0, -296, 16, 14, 0, 0, 7);
  ctx.fill();
  // ojos y cejas
  ctx.fillStyle = "#2b1b14";
  for (const sx of [-1, 1]) {
    ctx.beginPath();
    ctx.ellipse(sx * 30, -326, 7, 9 * blink, 0, 0, 7);
    ctx.fill();
  }
  ctx.fillStyle = "#fff";
  for (const sx of [-1, 1]) {
    ctx.save();
    ctx.translate(sx * 32, -346 - (talk ? mouth * 2 : 0));
    ctx.rotate(sx * 0.12);
    ctx.beginPath();
    ctx.ellipse(0, 0, 24, 8, 0, 0, 7);
    ctx.fill();
    ctx.restore();
  }
  // gorro
  ctx.fillStyle = "#c62d35";
  ctx.beginPath();
  ctx.moveTo(-84, -362);
  ctx.bezierCurveTo(-90, -450, -30, -500, 40, -480);
  ctx.bezierCurveTo(90, -470, 120, -440, 118 + Math.sin(t * 2) * 6, -388);
  ctx.lineTo(84, -362);
  ctx.closePath();
  ctx.fill();
  ctx.fillStyle = "#fff";
  roundRect(ctx, -96, -380, 192, 40, 20);
  ctx.fill();
  ctx.beginPath();
  ctx.arc(120 + Math.sin(t * 2) * 6, -380, 23, 0, 7);
  ctx.fill();
  ctx.restore();
}

// ───────────────────────── marcos, regalos, pergaminos ─────────────────────────
function drawCover(ctx: CanvasRenderingContext2D, img: CanvasImageSource & { width: number; height: number }, x: number, y: number, w: number, h: number) {
  const el = img as Partial<HTMLImageElement>;
  const iw = el.naturalWidth || img.width || 400;
  const ih = el.naturalHeight || img.height || 400;
  const s = Math.max(w / iw, h / ih);
  const sw = w / s;
  const sh = h / s;
  ctx.drawImage(img, (iw - sw) / 2, (ih - sh) / 2, sw, sh, x, y, w, h);
}

interface FrameOpts {
  img?: HTMLImageElement;
  fallback?: string;
  tilt?: number;
  hang?: boolean;
  children?: (HTMLImageElement | undefined)[];
}

/** Marco dorado centrado en (cx, cy) con foto. */
function drawGoldFrame(ctx: CanvasRenderingContext2D, cx: number, cy: number, w: number, h: number, o: FrameOpts) {
  const pad = Math.max(12, Math.round(w * 0.065));
  const mat = Math.max(6, Math.round(w * 0.035));
  ctx.save();
  ctx.translate(cx, cy - (o.hang ? 0 : 0));
  if (o.hang) {
    // cuerda desde arriba
    ctx.strokeStyle = "#e7d29a";
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.moveTo(-w / 2 - pad + 10, -h / 2 - pad + 6);
    ctx.lineTo(0, -h / 2 - pad - 40);
    ctx.lineTo(w / 2 + pad - 10, -h / 2 - pad + 6);
    ctx.stroke();
    ctx.fillStyle = GOLD;
    ctx.beginPath();
    ctx.arc(0, -h / 2 - pad - 40, 5, 0, 7);
    ctx.fill();
  }
  ctx.rotate(o.tilt ?? 0);
  ctx.shadowColor = "rgba(0,0,0,.55)";
  ctx.shadowBlur = 28;
  ctx.shadowOffsetY = 12;
  const g = ctx.createLinearGradient(-w / 2, -h / 2, w / 2, h / 2);
  g.addColorStop(0, GOLD_LIGHT);
  g.addColorStop(0.25, GOLD);
  g.addColorStop(0.5, GOLD_DARK);
  g.addColorStop(0.75, GOLD);
  g.addColorStop(1, GOLD_LIGHT);
  ctx.fillStyle = g;
  roundRect(ctx, -w / 2 - pad, -h / 2 - pad, w + pad * 2, h + pad * 2, 14);
  ctx.fill();
  ctx.shadowColor = "transparent";
  // bisel
  ctx.strokeStyle = "rgba(255,248,210,.7)";
  ctx.lineWidth = 2;
  roundRect(ctx, -w / 2 - pad + 4, -h / 2 - pad + 4, w + pad * 2 - 8, h + pad * 2 - 8, 11);
  ctx.stroke();
  ctx.fillStyle = "#4a3208";
  roundRect(ctx, -w / 2 - 3, -h / 2 - 3, w + 6, h + 6, 4);
  ctx.fill();
  ctx.fillStyle = CREAM;
  ctx.fillRect(-w / 2, -h / 2, w, h);
  // foto
  const px = -w / 2 + mat;
  const py = -h / 2 + mat;
  const pw = w - mat * 2;
  const ph = h - mat * 2;
  ctx.save();
  ctx.beginPath();
  ctx.rect(px, py, pw, ph);
  ctx.clip();
  if (o.children && o.children.some(Boolean)) {
    const imgs = o.children.filter((i): i is HTMLImageElement => !!i);
    const sw = pw / imgs.length;
    imgs.forEach((im, i) => {
      ctx.save();
      ctx.beginPath();
      ctx.rect(px + i * sw, py, sw, ph);
      ctx.clip();
      drawCover(ctx, im, px + i * sw, py, sw, ph);
      ctx.restore();
    });
  } else if (o.img) {
    drawCover(ctx, o.img, px, py, pw, ph);
  } else {
    const bg = ctx.createLinearGradient(px, py, px, py + ph);
    bg.addColorStop(0, "#2f6d49");
    bg.addColorStop(1, "#173b28");
    ctx.fillStyle = bg;
    ctx.fillRect(px, py, pw, ph);
    ctx.fillStyle = "rgba(255,255,255,.14)";
    ctx.beginPath();
    ctx.arc(0, py + ph * 0.42, Math.min(pw, ph) * 0.2, 0, 7);
    ctx.ellipse(0, py + ph * 0.98, pw * 0.38, ph * 0.3, 0, 0, 7);
    ctx.fill();
    ctx.fillStyle = GOLD_LIGHT;
    ctx.font = `700 ${Math.round(Math.min(pw, ph) * 0.34)}px ${SERIF}`;
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.fillText((o.fallback ?? "★").slice(0, 1).toUpperCase(), 0, py + ph * 0.44);
    ctx.textBaseline = "alphabetic";
    ctx.textAlign = "left";
  }
  // brillo
  const shine = ctx.createLinearGradient(px, py, px + pw, py + ph);
  shine.addColorStop(0, "rgba(255,255,255,.18)");
  shine.addColorStop(0.35, "rgba(255,255,255,0)");
  ctx.fillStyle = shine;
  ctx.fillRect(px, py, pw, ph);
  ctx.restore();
  // adornos de esquina
  ctx.fillStyle = GOLD_LIGHT;
  for (const [sx, sy] of [[-1, -1], [1, -1], [-1, 1], [1, 1]]) {
    ctx.beginPath();
    ctx.arc(sx * (w / 2 + pad / 2 - 1), sy * (h / 2 + pad / 2 - 1), Math.max(4, pad * 0.3), 0, 7);
    ctx.fill();
  }
  ctx.restore();
}

function drawNamePlate(ctx: CanvasRenderingContext2D, cx: number, y: number, text: string, maxW: number, size = 44) {
  ctx.save();
  let fs = size;
  ctx.font = `700 ${fs}px ${SERIF}`;
  while (ctx.measureText(text).width > maxW - 60 && fs > 20) {
    fs -= 2;
    ctx.font = `700 ${fs}px ${SERIF}`;
  }
  const w = Math.max(220, ctx.measureText(text).width + 70);
  const h = fs + 26;
  const g = ctx.createLinearGradient(0, y, 0, y + h);
  g.addColorStop(0, "#7a4a28");
  g.addColorStop(1, "#4a2a14");
  ctx.shadowColor = "rgba(0,0,0,.5)";
  ctx.shadowBlur = 14;
  ctx.shadowOffsetY = 6;
  ctx.fillStyle = g;
  roundRect(ctx, cx - w / 2, y, w, h, 10);
  ctx.fill();
  ctx.shadowColor = "transparent";
  ctx.strokeStyle = GOLD;
  ctx.lineWidth = 3;
  roundRect(ctx, cx - w / 2 + 5, y + 5, w - 10, h - 10, 7);
  ctx.stroke();
  ctx.fillStyle = CREAM;
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillText(text, cx, y + h / 2 + 2);
  ctx.restore();
}

function drawGift(ctx: CanvasRenderingContext2D, cx: number, baseY: number, size: number, t: number, color: string, active: boolean, dim: boolean, i: number) {
  const lift = active ? Math.abs(Math.sin(t * 3)) * 10 : 0;
  const sc = active ? 1.14 + Math.sin(t * 3) * 0.015 : 1;
  ctx.save();
  ctx.globalAlpha = dim ? 0.55 : 1;
  ctx.translate(cx, baseY);
  ctx.scale(sc, sc);
  if (active) {
    const gl = ctx.createRadialGradient(0, -size * 0.6, 4, 0, -size * 0.6, size * 1.5);
    gl.addColorStop(0, "rgba(255,226,130,.75)");
    gl.addColorStop(1, "rgba(255,226,130,0)");
    ctx.fillStyle = gl;
    ctx.fillRect(-size * 1.6, -size * 2.2, size * 3.2, size * 3);
  }
  ctx.fillStyle = "rgba(0,0,0,.3)";
  ctx.beginPath();
  ctx.ellipse(0, 2, size * 0.7, size * 0.1, 0, 0, 7);
  ctx.fill();
  const bh = size * 0.78;
  const g = ctx.createLinearGradient(-size / 2, 0, size / 2, 0);
  g.addColorStop(0, shade(color, -30));
  g.addColorStop(0.5, color);
  g.addColorStop(1, shade(color, -40));
  ctx.fillStyle = g;
  ctx.fillRect(-size / 2, -bh, size, bh);
  ctx.fillStyle = GOLD;
  ctx.fillRect(-size * 0.07, -bh, size * 0.14, bh);
  // tapa
  ctx.save();
  ctx.translate(0, -lift);
  ctx.fillStyle = shade(color, 12);
  ctx.fillRect(-size * 0.56, -bh - size * 0.2, size * 1.12, size * 0.22);
  ctx.fillStyle = GOLD;
  ctx.fillRect(-size * 0.07, -bh - size * 0.2, size * 0.14, size * 0.22);
  // lazo
  ctx.fillStyle = GOLD_LIGHT;
  for (const sx of [-1, 1]) {
    ctx.save();
    ctx.translate(sx * size * 0.17, -bh - size * 0.27);
    ctx.rotate(sx * 0.5);
    ctx.beginPath();
    ctx.ellipse(0, 0, size * 0.2, size * 0.11, 0, 0, 7);
    ctx.fill();
    ctx.restore();
  }
  ctx.fillStyle = GOLD;
  ctx.beginPath();
  ctx.arc(0, -bh - size * 0.25, size * 0.07, 0, 7);
  ctx.fill();
  ctx.restore();
  // interrogación
  ctx.fillStyle = "rgba(255,255,255,.9)";
  ctx.font = `700 ${Math.round(size * 0.4)}px ${SERIF}`;
  ctx.textAlign = "center";
  ctx.fillText("?", 0, -bh * 0.3 + (i % 2));
  if (active) {
    for (let k = 0; k < 6; k++) {
      const a = t * 1.5 + k * 1.05;
      const r = size * (0.8 + 0.2 * Math.sin(t * 2 + k));
      sparkle(ctx, Math.cos(a) * r, -size * 0.8 + Math.sin(a) * r * 0.8, 5 + (k % 3) * 2, 0.5 + 0.5 * Math.sin(t * 4 + k));
    }
  }
  ctx.restore();
}

function shade(hex: string, amt: number): string {
  const n = parseInt(hex.slice(1), 16);
  const r = Math.min(255, Math.max(0, (n >> 16) + amt));
  const g = Math.min(255, Math.max(0, ((n >> 8) & 255) + amt));
  const b = Math.min(255, Math.max(0, (n & 255) + amt));
  return `rgb(${r},${g},${b})`;
}

function sparkle(ctx: CanvasRenderingContext2D, x: number, y: number, r: number, a: number) {
  ctx.save();
  ctx.globalAlpha = Math.max(0, a);
  ctx.fillStyle = "#fff3b0";
  ctx.beginPath();
  for (let i = 0; i < 8; i++) {
    const rad = i % 2 === 0 ? r : r * 0.3;
    const ang = (i * Math.PI) / 4;
    ctx.lineTo(x + Math.cos(ang) * rad, y + Math.sin(ang) * rad);
  }
  ctx.closePath();
  ctx.fill();
  ctx.restore();
}

function wrapLines(ctx: CanvasRenderingContext2D, text: string, maxW: number): string[] {
  const words = text.split(/\s+/);
  const lines: string[] = [];
  let cur = "";
  for (const w of words) {
    const test = cur ? `${cur} ${w}` : w;
    if (ctx.measureText(test).width > maxW && cur) {
      lines.push(cur);
      cur = w;
    } else cur = test;
  }
  if (cur) lines.push(cur);
  return lines;
}

function drawParchment(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, title: string, body: string, reveal: number) {
  const hh = h * easeOutCubic(reveal);
  if (hh < 6) return;
  ctx.save();
  ctx.shadowColor = "rgba(0,0,0,.5)";
  ctx.shadowBlur = 24;
  ctx.shadowOffsetY = 10;
  const g = ctx.createLinearGradient(x, y, x, y + hh);
  g.addColorStop(0, "#fbf0d2");
  g.addColorStop(1, "#ecd7a2");
  ctx.fillStyle = g;
  roundRect(ctx, x, y, w, hh, 16);
  ctx.fill();
  ctx.shadowColor = "transparent";
  ctx.strokeStyle = "#a9792f";
  ctx.lineWidth = 3;
  roundRect(ctx, x + 8, y + 8, w - 16, Math.max(0, hh - 16), 11);
  ctx.stroke();
  // rodillos
  ctx.fillStyle = "#8a5a2b";
  roundRect(ctx, x - 12, y - 8, w + 24, 18, 9);
  ctx.fill();
  roundRect(ctx, x - 12, y + hh - 10, w + 24, 18, 9);
  ctx.fill();
  if (reveal > 0.85) {
    ctx.beginPath();
    ctx.rect(x + 16, y + 16, w - 32, h - 32);
    ctx.clip();
    ctx.fillStyle = "#8a5a1b";
    ctx.textAlign = "center";
    ctx.font = `600 italic 22px ${SERIF}`;
    ctx.font = `600 italic 19px ${SERIF}`;
    ctx.fillText(title.toUpperCase().split("").join(" "), x + w / 2, y + 44);
    ctx.strokeStyle = "#b98a3a";
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.moveTo(x + w / 2 - 70, y + 56);
    ctx.lineTo(x + w / 2 + 70, y + 56);
    ctx.stroke();
    const areaTop = y + 68;
    const areaH = h - 68 - 26;
    let fs = 36;
    let lines: string[] = [];
    for (; fs >= 18; fs -= 2) {
      ctx.font = `italic 400 ${fs}px ${SERIF}`;
      lines = wrapLines(ctx, `“${body}”`, w - 90);
      if (lines.length * fs * 1.25 <= areaH) break;
    }
    ctx.fillStyle = "#4a2a10";
    const total = lines.length * fs * 1.25;
    lines.forEach((ln, i) => ctx.fillText(ln, x + w / 2, areaTop + (areaH - total) / 2 + fs * 0.95 + i * fs * 1.25));
  }
  ctx.restore();
}

function drawTag(ctx: CanvasRenderingContext2D, x: number, y: number, text: string, kind: "interest" | "strength" | "occasion", appear: number) {
  if (appear <= 0) return;
  const a = easeOutBack(appear);
  ctx.save();
  ctx.globalAlpha = clamp01(appear * 1.5);
  ctx.translate(x, y);
  ctx.scale(a, a);
  ctx.font = `600 22px ${SANS}`;
  const icon = kind === "strength" ? "★ " : kind === "occasion" ? "✦ " : "";
  const label = icon + text;
  const w = Math.min(300, ctx.measureText(label).width + 40);
  const fill = kind === "strength" ? "#1f5e3d" : kind === "occasion" ? "#8a1f2b" : CREAM;
  const fg = kind === "interest" ? "#4a2a10" : "#fff6d6";
  ctx.shadowColor = "rgba(0,0,0,.4)";
  ctx.shadowBlur = 10;
  ctx.shadowOffsetY = 4;
  ctx.fillStyle = fill;
  roundRect(ctx, 0, -20, w, 40, 20);
  ctx.fill();
  ctx.shadowColor = "transparent";
  ctx.strokeStyle = GOLD;
  ctx.lineWidth = 2;
  roundRect(ctx, 0, -20, w, 40, 20);
  ctx.stroke();
  ctx.fillStyle = fg;
  ctx.textBaseline = "middle";
  ctx.textAlign = "left";
  let shown = label;
  while (ctx.measureText(shown).width > w - 30 && shown.length > 3) shown = shown.slice(0, -2);
  ctx.fillText(shown === label ? label : shown + "…", 20, 2);
  ctx.restore();
}

function drawLabel(ctx: CanvasRenderingContext2D, text: string, t: number) {
  const a = easeOutCubic(t / 0.8);
  ctx.save();
  ctx.globalAlpha = a;
  const y = 98 + (1 - a) * -14;
  ctx.textAlign = "center";
  ctx.font = `700 30px ${SERIF}`;
  const label = text.toUpperCase();
  try {
    (ctx as unknown as { letterSpacing: string }).letterSpacing = "6px";
  } catch {
    /* navegador sin letterSpacing */
  }
  const w = ctx.measureText(label).width;
  ctx.shadowColor = "rgba(0,0,0,.7)";
  ctx.shadowBlur = 12;
  ctx.fillStyle = GOLD_LIGHT;
  ctx.fillText(label, W / 2 + 3, y);
  ctx.shadowColor = "transparent";
  (ctx as unknown as { letterSpacing: string }).letterSpacing = "0px";
  // adornos
  ctx.strokeStyle = GOLD;
  ctx.lineWidth = 2;
  for (const s of [-1, 1]) {
    ctx.beginPath();
    ctx.moveTo(W / 2 + s * (w / 2 + 28), y - 10);
    ctx.lineTo(W / 2 + s * (w / 2 + 120), y - 10);
    ctx.stroke();
    ctx.fillStyle = GOLD;
    ctx.save();
    ctx.translate(W / 2 + s * (w / 2 + 18), y - 10);
    ctx.rotate(Math.PI / 4);
    ctx.fillRect(-4, -4, 8, 8);
    ctx.restore();
  }
  ctx.restore();
}

function drawSubtitles(ctx: CanvasRenderingContext2D, text: string) {
  if (!text) return;
  ctx.save();
  ctx.font = `600 31px ${SANS}`;
  const lines = wrapLines(ctx, text, 1040).slice(0, 3);
  const lh = 42;
  const bw = Math.min(1120, Math.max(...lines.map((l) => ctx.measureText(l).width)) + 56);
  const bh = lines.length * lh + 26;
  const x = W / 2 - bw / 2;
  const y = H - 30 - bh;
  ctx.fillStyle = "rgba(14,7,3,.72)";
  roundRect(ctx, x, y, bw, bh, 18);
  ctx.fill();
  ctx.strokeStyle = "rgba(212,168,47,.55)";
  ctx.lineWidth = 2;
  roundRect(ctx, x, y, bw, bh, 18);
  ctx.stroke();
  ctx.fillStyle = "#fff8e6";
  ctx.textAlign = "center";
  lines.forEach((l, i) => ctx.fillText(l, W / 2, y + 13 + lh * (i + 0.72)));
  ctx.restore();
}

// ───────────────────────── escenas ─────────────────────────
const GIFT_COLORS = ["#b3242b", "#1f6e45", "#2459a6", "#8e44ad", "#d35400"];

function childById(children: Child[], id?: string) {
  return children.find((c) => c.id === id);
}

function clueFor(c: Child | undefined, lang: Lang) {
  const raw = c?.giftClue.trim().replace(/[.!]+$/, "");
  return raw || FALLBACK_CLUE[lang];
}

function sceneGreeting(ctx: CanvasRenderingContext2D, s: FrameState) {
  drawSanta(ctx, 320, 770, 1.12, s.t, s.speaking, true);
  const n = s.children.length;
  const fw = n === 1 ? 250 : n === 2 ? 210 : Math.max(100, Math.floor((520 - (n - 1) * 30) / n));
  const fh = Math.round(fw * 1.24);
  const gap = n > 2 ? 30 : 36;
  const total = n * fw + (n - 1) * gap;
  const startX = 945 - total / 2 + fw / 2;
  s.children.forEach((c, i) => {
    const enter = easeOutBack((s.t - 0.5 - i * 0.35) / 0.8);
    const cy = 200 + fh / 2 + (1 - enter) * -420;
    const cx = startX + i * (fw + gap);
    drawGoldFrame(ctx, cx, cy, fw, fh, {
      img: s.images.photos[c.id],
      fallback: c.name,
      hang: true,
      tilt: Math.sin(s.t * 1.4 + i * 1.3) * 0.035,
    });
    if (enter > 0.9) {
      ctx.save();
      ctx.globalAlpha = clamp01((enter - 0.9) * 10);
      ctx.font = `700 ${n > 3 ? 20 : 26}px ${SERIF}`;
      ctx.fillStyle = CREAM;
      ctx.textAlign = "center";
      ctx.shadowColor = "rgba(0,0,0,.7)";
      ctx.shadowBlur = 8;
      ctx.fillText(c.name, cx, cy + fh / 2 + 44);
      ctx.restore();
    }
  });
}

function sceneChild(ctx: CanvasRenderingContext2D, s: FrameState) {
  const c = childById(s.children, s.scene.childId);
  drawSanta(ctx, 250, 770, 1.0, s.t, s.speaking, false);
  const enter = easeOutBack((s.t - 0.2) / 0.9);
  const fw = 250;
  const fh = 310;
  const cx = 760;
  const cy = 318 + (1 - enter) * -420;
  drawGoldFrame(ctx, cx, cy, fw, fh, { img: c && s.images.photos[c.id], fallback: c?.name, hang: true, tilt: Math.sin(s.t * 1.2) * 0.025 });
  if (c && s.t > 0.9) {
    ctx.save();
    ctx.globalAlpha = clamp01((s.t - 0.9) / 0.5);
    drawNamePlate(ctx, cx, 504, c.name, 420, 40);
    ctx.restore();
  }
  if (!c) return;
  const lang = s.scene.lang;
  const tags: { text: string; kind: "interest" | "strength" | "occasion" }[] = [
    ...c.interests.slice(0, 3).map((t) => ({ text: t[lang], kind: "interest" as const })),
    ...c.strengths.slice(0, 2).map((t) => ({ text: t[lang], kind: "strength" as const })),
  ];
  if (c.occasion.kind === "birthday") tags.push({ text: lang === "es" ? "¡Cumpleaños pronto!" : "Birthday soon!", kind: "occasion" });
  else if (c.occasion.kind === "other" && c.occasion.note.trim()) tags.push({ text: c.occasion.note.trim(), kind: "occasion" });
  tags.slice(0, 6).forEach((tg, i) => drawTag(ctx, 975, 200 + i * 56, tg.text, tg.kind, (s.t - 1.2 - i * 0.45) / 0.5));
}

function sceneClue(ctx: CanvasRenderingContext2D, s: FrameState) {
  drawSanta(ctx, 190, 770, 0.92, s.t, s.speaking, false);
  const n = s.children.length;
  // mesa
  const tg = ctx.createLinearGradient(0, 520, 0, 610);
  tg.addColorStop(0, "#8a5a33");
  tg.addColorStop(1, "#4a2d17");
  ctx.fillStyle = tg;
  ctx.fillRect(380, 520, 900, 90);
  ctx.fillStyle = "rgba(255,225,170,.25)";
  ctx.fillRect(380, 520, 900, 4);
  const size = n <= 3 ? 124 : 100;
  const spacing = n <= 3 ? 210 : 164;
  const startX = 830 - ((n - 1) * spacing) / 2;
  const active = s.scene.childId;
  s.children.forEach((c, i) => {
    const x = startX + i * spacing;
    const isActive = c.id === active;
    drawGift(ctx, x, 520, size, s.t + i, GIFT_COLORS[i % GIFT_COLORS.length], isActive, !isActive, i);
    ctx.save();
    ctx.font = `700 ${n > 3 ? 18 : 22}px ${SERIF}`;
    ctx.fillStyle = isActive ? GOLD_LIGHT : "rgba(251,241,217,.7)";
    ctx.textAlign = "center";
    ctx.fillText(c.name, x, 570);
    ctx.restore();
  });
  const c = childById(s.children, active);
  const title = s.scene.lang === "es" ? `Pista secreta para ${c?.name ?? ""}` : `Secret clue for ${c?.name ?? ""}`;
  drawParchment(ctx, 520, 124, 660, 210, title, clueFor(c, s.scene.lang), (s.t - 0.4) / 0.9);
}

function sceneClosing(ctx: CanvasRenderingContext2D, s: FrameState) {
  drawSanta(ctx, 250, 770, 1.0, s.t, s.speaking, true);
  const enter = easeOutBack((s.t - 0.2) / 0.9);
  const fw = 400;
  const fh = 250;
  const cy = 300 + (1 - enter) * -400;
  const kids = s.children.map((c) => s.images.photos[c.id]);
  drawGoldFrame(ctx, 790, cy, fw, fh, {
    img: s.images.group,
    children: s.images.group ? undefined : kids,
    fallback: s.familyName || s.children[0]?.name,
    hang: true,
    tilt: Math.sin(s.t * 1.1) * 0.02,
  });
  const merry = s.scene.lang === "es" ? "¡Feliz Navidad!" : "Merry Christmas!";
  if (s.t > 1) {
    const a = easeOutCubic((s.t - 1) / 0.8);
    ctx.save();
    ctx.globalAlpha = a;
    ctx.textAlign = "center";
    ctx.shadowColor = "rgba(0,0,0,.7)";
    ctx.shadowBlur = 16;
    ctx.fillStyle = GOLD_LIGHT;
    ctx.font = `italic 700 62px ${SERIF}`;
    ctx.fillText(merry, 790, 520 + (1 - a) * 20);
    if (s.familyName.trim()) {
      ctx.font = `400 28px ${SERIF}`;
      ctx.fillStyle = CREAM;
      ctx.fillText(s.familyName.trim(), 790, 562);
    }
    ctx.restore();
  }
  for (let k = 0; k < 14; k++) {
    sparkle(ctx, 480 + ((k * 137) % 740), 140 + ((k * 89) % 380), 6 + (k % 3) * 3, 0.5 + 0.5 * Math.sin(s.t * 3 + k * 1.3));
  }
}

export function drawFrame(ctx: CanvasRenderingContext2D, s: FrameState) {
  if (!bgCache) bgCache = buildBackground();
  ctx.clearRect(0, 0, W, H);
  ctx.drawImage(bgCache, 0, 0);
  drawLights(ctx, s.t);
  drawSnow(ctx, s.t + s.scene.id.length, s.scene.kind === "closing" ? 130 : 70);
  switch (s.scene.kind) {
    case "greeting":
      sceneGreeting(ctx, s);
      break;
    case "child":
      sceneChild(ctx, s);
      break;
    case "clue":
      sceneClue(ctx, s);
      break;
    case "closing":
      sceneClosing(ctx, s);
      break;
  }
  drawLabel(ctx, s.scene.label, s.t);
  if (s.subtitlesOn) drawSubtitles(ctx, s.subtitle);
  if (s.fade > 0) {
    ctx.fillStyle = `rgba(0,0,0,${clamp01(s.fade)})`;
    ctx.fillRect(0, 0, W, H);
  }
}

export async function loadFonts() {
  if (typeof document === "undefined" || !document.fonts) return;
  await Promise.all([
    document.fonts.load(`700 40px "Playfair Display"`),
    document.fonts.load(`italic 400 30px "Playfair Display"`),
    document.fonts.load(`italic 700 30px "Playfair Display"`),
    document.fonts.load(`600 30px "Inter Variable"`),
  ]).catch(() => undefined);
}
