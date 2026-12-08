// Geografi: jarak, rute ikut jalan (OSRM), dan gambar peta OSM ke canvas untuk poster.

export const SURABAYA = [-7.2575, 112.7521];
export const TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
export const ATTRIBUTION = "© OpenStreetMap contributors";
export const ROUTE_BLUE = "#4285F4";
export const ROUTE_EDGE = "#1A56C4";

export function pinColor(i, n) {
  if (n > 1 && i === 0) return "#34A853"; // awal
  if (i === n - 1) return "#EA4335"; // akhir
  return ROUTE_BLUE;
}

export function distanceM(a, b) {
  const R = 6371000;
  const toR = (d) => (d * Math.PI) / 180;
  const dLat = toR(b.lat - a.lat);
  const dLng = toR(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toR(a.lat)) * Math.cos(toR(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(h));
}

export const pathM = (pts) => pts.slice(1).reduce((s, p, i) => s + distanceM(pts[i], p), 0);

export function kmText(m) {
  return (m / 1000).toLocaleString("id-ID", { maximumFractionDigits: 1, minimumFractionDigits: 1 }) + " km";
}

/** Ambil maks. `max` titik merata (awal & akhir selalu ikut), batas server demo OSRM. */
export function sampleWaypoints(points, max = 25) {
  if (points.length <= max) return points;
  const step = (points.length - 1) / (max - 1);
  return Array.from({ length: max }, (_, i) => points[Math.round(i * step)]);
}

/** Rute mengikuti jalan dari OSRM. Null jika offline/gagal → pemanggil pakai garis lurus. */
export async function roadRoute(stops) {
  if (stops.length < 2) return null;
  const coords = sampleWaypoints(stops)
    .map((p) => `${p.lng.toFixed(6)},${p.lat.toFixed(6)}`)
    .join(";");
  try {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 12000);
    const r = await fetch(`https://router.project-osrm.org/route/v1/foot/${coords}?overview=full&geometries=geojson`, {
      signal: ctrl.signal,
    });
    clearTimeout(timer);
    if (!r.ok) return null;
    const j = await r.json();
    const c = j.routes && j.routes[0] && j.routes[0].geometry.coordinates;
    if (j.code !== "Ok" || !c || c.length < 2) return null;
    return c.map(([lng, lat]) => ({ lat, lng }));
  } catch (_) {
    return null;
  }
}

// ---- Proyeksi Web Mercator (sama dengan tile OSM) ----
const TS = 256;
function project(lat, lng, z) {
  const s = TS * 2 ** z;
  const sin = Math.sin((lat * Math.PI) / 180);
  return { x: ((lng + 180) / 360) * s, y: (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * s };
}

function loadTile(z, x, y) {
  const n = 2 ** z;
  const tx = ((x % n) + n) % n;
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = "anonymous"; // tile OSM mengizinkan CORS, jadi canvas tetap bisa diekspor
    img.onload = () => resolve(img);
    img.onerror = () => resolve(null);
    img.src = TILE_URL.replace("{z}", z).replace("{x}", tx).replace("{y}", y);
  });
}

/**
 * Gambar peta (tile OSM + rute gaya Google Maps + pin bernomor) ke canvas w×h.
 * center/zoom mengikuti tampilan peta yang diatur pengguna; zoom boleh pecahan.
 */
export async function renderMap({ center, zoom, w, h, route = [], stops = [], pinScale = 1 }) {
  const c = document.createElement("canvas");
  c.width = w;
  c.height = h;
  const g = c.getContext("2d");
  g.fillStyle = "#f2efe9";
  g.fillRect(0, 0, w, h);

  const z = Math.max(1, Math.min(19, Math.floor(zoom)));
  const k = 2 ** (zoom - z); // skala tile untuk zoom pecahan
  const ctr = project(center.lat, center.lng, z);
  const toPx = (p) => {
    const q = project(p.lat, p.lng, z);
    return { x: (q.x - ctr.x) * k + w / 2, y: (q.y - ctr.y) * k + h / 2 };
  };
  const x0 = Math.floor((ctr.x - w / 2 / k) / TS);
  const x1 = Math.floor((ctr.x + w / 2 / k) / TS);
  const y0 = Math.max(0, Math.floor((ctr.y - h / 2 / k) / TS));
  const y1 = Math.min(2 ** z - 1, Math.floor((ctr.y + h / 2 / k) / TS));
  const jobs = [];
  for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) jobs.push(loadTile(z, x, y).then((img) => ({ img, x, y })));
  for (const { img, x, y } of await Promise.all(jobs)) {
    if (!img) continue;
    const dx = (x * TS - ctr.x) * k + w / 2;
    const dy = (y * TS - ctr.y) * k + h / 2;
    g.drawImage(img, Math.floor(dx), Math.floor(dy), Math.ceil(TS * k) + 1, Math.ceil(TS * k) + 1);
  }

  if (route.length >= 2) {
    const pts = route.map(toPx);
    const stroke = (color, width) => {
      g.beginPath();
      pts.forEach((p, i) => (i ? g.lineTo(p.x, p.y) : g.moveTo(p.x, p.y)));
      g.strokeStyle = color;
      g.lineWidth = width;
      g.lineCap = "round";
      g.lineJoin = "round";
      g.stroke();
    };
    stroke(ROUTE_EDGE, 14 * pinScale);
    stroke(ROUTE_BLUE, 9 * pinScale);
  }
  stops.forEach((s, i) => drawPin(g, toPx(s), i + 1, pinColor(i, stops.length), pinScale));

  g.font = `600 ${14 * pinScale}px Nunito, sans-serif`;
  const tw = g.measureText(ATTRIBUTION).width;
  g.fillStyle = "rgba(255,255,255,.85)";
  g.fillRect(0, h - 22 * pinScale, tw + 14 * pinScale, 22 * pinScale);
  g.fillStyle = "#444";
  g.fillText(ATTRIBUTION, 7 * pinScale, h - 6 * pinScale);
  return c;
}

/** Pin tetes bernomor; ujung bawah tepat di titik koordinat. */
export function drawPin(g, p, num, color, s = 1) {
  const r = 17 * s;
  const cy = p.y - 26 * s;
  g.beginPath();
  g.arc(p.x, cy, r, Math.PI * 0.8, Math.PI * 0.2, false);
  g.lineTo(p.x, p.y);
  g.closePath();
  g.fillStyle = color;
  g.fill();
  g.lineWidth = 3 * s;
  g.strokeStyle = "#fff";
  g.stroke();
  g.fillStyle = "#fff";
  g.font = `800 ${(num > 9 ? 14 : 17) * s}px "Baloo 2", sans-serif`;
  g.textAlign = "center";
  g.textBaseline = "middle";
  g.fillText(String(num), p.x, cy + 1 * s);
  g.textAlign = "start";
  g.textBaseline = "alphabetic";
}
