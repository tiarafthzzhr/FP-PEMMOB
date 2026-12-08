// Kartu bagikan (polaroid & poster) digambar ke canvas, lalu diekspor jadi PNG.
import { pinColor } from "./geo.js";

const W = 1080;
const INK = "#5a2346";
const MUTED = "#9a5a80";
const HOT = "#ff3d8b";
const PINK = "#ff6fae";
const FOOT = "📍 SnapMap · Jurnal Perjalanan";

async function fontsReady() {
  try {
    await Promise.all([
      document.fonts.load('800 60px "Baloo 2"'),
      document.fonts.load('700 30px Nunito'),
    ]);
  } catch (_) {}
}

function canvas(h) {
  const c = document.createElement("canvas");
  c.width = W;
  c.height = h;
  return [c, c.getContext("2d")];
}

function roundRect(g, x, y, w, h, r) {
  g.beginPath();
  g.moveTo(x + r, y);
  g.arcTo(x + w, y, x + w, y + h, r);
  g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r);
  g.arcTo(x, y, x + w, y, r);
  g.closePath();
}

/** Gambar sumber memenuhi kotak (center-crop) dengan sudut membulat. */
export function drawCover(g, src, x, y, w, h, r = 0) {
  const sw = src.naturalWidth || src.width;
  const sh = src.naturalHeight || src.height;
  const k = Math.max(w / sw, h / sh);
  const cw = w / k;
  const ch = h / k;
  g.save();
  if (r) {
    roundRect(g, x, y, w, h, r);
    g.clip();
  }
  g.drawImage(src, (sw - cw) / 2, (sh - ch) / 2, cw, ch, x, y, w, h);
  g.restore();
}

/** Teks dengan word-wrap; mengembalikan y setelah baris terakhir. */
function wrap(g, text, x, y, maxW, lineH, maxLines) {
  const words = String(text).split(/\s+/);
  let line = "";
  let lines = 0;
  for (let i = 0; i < words.length; i++) {
    const test = line ? line + " " + words[i] : words[i];
    if (g.measureText(test).width > maxW && line) {
      lines++;
      if (lines === maxLines) {
        let cut = line;
        while (g.measureText(cut + "…").width > maxW && cut.length) cut = cut.slice(0, -1);
        g.fillText(cut + "…", x, y);
        return y + lineH;
      }
      g.fillText(line, x, y);
      y += lineH;
      line = words[i];
    } else line = test;
  }
  if (line) {
    g.fillText(line, x, y);
    y += lineH;
  }
  return y;
}

function ellipsize(g, text, maxW) {
  let t = String(text);
  if (g.measureText(t).width <= maxW) return t;
  while (t.length && g.measureText(t + "…").width > maxW) t = t.slice(0, -1);
  return t + "…";
}

function footer(g, h) {
  g.font = '800 30px "Baloo 2", sans-serif';
  g.fillStyle = "rgba(90,35,70,.55)";
  g.textAlign = "center";
  g.fillText(FOOT, W / 2, h - 50);
  g.textAlign = "start";
}

function hearts(g, h) {
  const icons = ["💖", "✨", "🌸", "💕"];
  g.globalAlpha = 0.35;
  for (let i = 0; i < 18; i++) {
    g.font = `${34 + (i % 3) * 16}px sans-serif`;
    g.fillText(icons[i % 4], (i * 263) % W, 60 + ((i * 397) % (h - 100)));
  }
  g.globalAlpha = 1;
}

/** Polaroid 1080×1350 (rasio 4:5, pas untuk feed). */
export async function polaroid({ photo, title, place, meta }) {
  await fontsReady();
  const h = 1350;
  const [c, g] = canvas(h);
  const bg = g.createLinearGradient(0, 0, W, h);
  bg.addColorStop(0, "#ffd6ea");
  bg.addColorStop(1, "#eadcff");
  g.fillStyle = bg;
  g.fillRect(0, 0, W, h);
  hearts(g, h);

  g.save();
  g.translate(W / 2, 660);
  g.rotate((-2.5 * Math.PI) / 180);
  g.translate(-W / 2, -660);
  g.fillStyle = "rgba(90,35,70,.22)";
  g.fillRect(122, 136, 860, 1090);
  g.fillStyle = "#fff";
  g.fillRect(110, 120, 860, 1090);
  drawCover(g, photo, 150, 160, 780, 780);
  g.fillStyle = INK;
  g.font = '800 58px "Baloo 2", sans-serif';
  let y = wrap(g, title, 150, 1015, 780, 60, 2);
  if (place) {
    g.font = '800 36px "Baloo 2", sans-serif';
    g.fillStyle = "#d6337f";
    g.fillText(ellipsize(g, "📍 " + place, 780), 150, y + 6);
    y += 46;
  }
  g.font = "700 28px Nunito, sans-serif";
  g.fillStyle = MUTED;
  g.fillText(ellipsize(g, meta, 780), 150, y + 8);
  g.restore();

  g.save();
  g.translate(W / 2, 120);
  g.rotate((-8 * Math.PI) / 180);
  g.fillStyle = "rgba(255,111,174,.6)";
  g.fillRect(-130, -30, 260, 60);
  g.restore();
  footer(g, h);
  return c;
}

/** Poster lokasi 1080×1920: foto di atas, peta titik lokasi di bawah. */
export async function locationPoster({ photo, title, place, meta, map }) {
  await fontsReady();
  const h = 1920;
  const [c, g] = canvas(h);
  g.fillStyle = "#fff5f9";
  g.fillRect(0, 0, W, h);
  drawCover(g, photo, 0, 0, W, 1000);
  const sh = g.createLinearGradient(0, 560, 0, 1000);
  sh.addColorStop(0, "rgba(0,0,0,0)");
  sh.addColorStop(1, "rgba(0,0,0,.6)");
  g.fillStyle = sh;
  g.fillRect(0, 560, W, 440);
  g.fillStyle = "#fff";
  g.font = '800 76px "Baloo 2", sans-serif';
  wrap(g, title, 60, 880, 960, 78, 2);
  g.font = "700 32px Nunito, sans-serif";
  g.fillText(ellipsize(g, meta, 960), 60, 950);

  g.fillStyle = "rgba(90,35,70,.2)";
  roundRect(g, 60, 1074, 960, 580, 40);
  g.fill();
  drawCover(g, map, 60, 1060, 960, 580, 40);
  g.lineWidth = 8;
  g.strokeStyle = "#fff";
  roundRect(g, 60, 1060, 960, 580, 40);
  g.stroke();
  if (place) {
    g.font = '800 44px "Baloo 2", sans-serif';
    g.fillStyle = "#d6337f";
    wrap(g, "📍 " + place, 60, 1720, 960, 50, 2);
  }
  footer(g, h);
  return c;
}

/** Poster rute 1080×1920: judul, peta rute gaya Google Maps, statistik, daftar tempat. */
export async function routePoster({ title, dateText, stats, map, stops }) {
  await fontsReady();
  const h = 1920;
  const [c, g] = canvas(h);
  g.fillStyle = "#fff5f9";
  g.fillRect(0, 0, W, h);
  const hd = g.createLinearGradient(0, 0, W, 760);
  hd.addColorStop(0, PINK);
  hd.addColorStop(1, "#ffa6cf");
  g.fillStyle = hd;
  g.fillRect(0, 0, W, 760);
  hearts(g, 700);

  g.fillStyle = "#fff";
  g.font = '800 72px "Baloo 2", sans-serif';
  let y = wrap(g, title, 60, 130, 960, 74, 2);
  g.font = "700 32px Nunito, sans-serif";
  g.fillText(dateText, 60, y + 4);

  const top = y + 60;
  g.fillStyle = "rgba(90,35,70,.2)";
  roundRect(g, 60, top + 14, 960, 860, 40);
  g.fill();
  drawCover(g, map, 60, top, 960, 860, 40);
  g.lineWidth = 8;
  g.strokeStyle = "#fff";
  roundRect(g, 60, top, 960, 860, 40);
  g.stroke();

  const pillW = (960 - 40) / 3;
  const pTop = top + 900;
  stats.forEach((s, i) => {
    const x = 60 + i * (pillW + 20);
    g.fillStyle = "#fff";
    roundRect(g, x, pTop, pillW, 90, 45);
    g.fill();
    g.lineWidth = 4;
    g.strokeStyle = "#f3cfe1";
    g.stroke();
    g.fillStyle = INK;
    g.font = '800 34px "Baloo 2", sans-serif';
    g.textAlign = "center";
    g.fillText(ellipsize(g, s, pillW - 30), x + pillW / 2, pTop + 58);
    g.textAlign = "start";
  });

  let rowY = pTop + 130;
  const MAX = 4;
  stops.slice(0, MAX).forEach((s, i) => {
    const col = pinColor(i, stops.length);
    g.fillStyle = col;
    g.beginPath();
    g.arc(100, rowY + 50, 34, 0, Math.PI * 2);
    g.fill();
    g.fillStyle = "#fff";
    g.font = '800 34px "Baloo 2", sans-serif';
    g.textAlign = "center";
    g.fillText(String(i + 1), 100, rowY + 62);
    g.textAlign = "start";
    if (s.thumb) drawCover(g, s.thumb, 160, rowY, 100, 100, 22);
    g.fillStyle = INK;
    g.font = '800 36px "Baloo 2", sans-serif';
    g.fillText(ellipsize(g, s.title, 740), 290, rowY + 44);
    g.font = "700 26px Nunito, sans-serif";
    g.fillStyle = MUTED;
    g.fillText(ellipsize(g, s.time, 740), 290, rowY + 84);
    rowY += 120;
  });
  if (stops.length > MAX) {
    g.font = "700 28px Nunito, sans-serif";
    g.fillStyle = MUTED;
    g.fillText(`+${stops.length - MAX} tempat lainnya`, 60, rowY + 30);
  }
  footer(g, h);
  return c;
}

/** Gambar placeholder lucu untuk data contoh (gradien + emoji). */
export function sampleImage(colors, emoji) {
  const c = document.createElement("canvas");
  c.width = 1200;
  c.height = 900;
  const x = c.getContext("2d");
  const gr = x.createLinearGradient(0, 0, 0, 900);
  gr.addColorStop(0, colors[0]);
  gr.addColorStop(0.62, colors[1]);
  gr.addColorStop(0.62, "#c8f7dc");
  gr.addColorStop(1, "#9ee6bd");
  x.fillStyle = gr;
  x.fillRect(0, 0, 1200, 900);
  x.fillStyle = "rgba(255,255,255,.85)";
  [[200, 160], [760, 120], [1000, 220]].forEach(([cx, cy]) => {
    x.beginPath();
    x.ellipse(cx, cy, 110, 44, 0, 0, Math.PI * 2);
    x.fill();
  });
  x.font = "340px sans-serif";
  x.textAlign = "center";
  x.fillText(emoji, 600, 640);
  return new Promise((r) => c.toBlob(r, "image/jpeg", 0.88));
}
