// SnapMap web: peta, entri foto, trip, dan bagikan poster.
// Data disimpan di IndexedDB perangkat (offline-first) dan disinkron ke Supabase jika login.
import { db, requestPersistence } from "./db.js";
import { readExif, resize, loadImage, currentPosition, reverseGeocode, searchPlaces, suggestPlaces } from "./media.js";
import { SURABAYA, TILE_URL, ATTRIBUTION, ROUTE_BLUE, ROUTE_EDGE, pinColor, pathM, kmText, roadRoute, renderMap } from "./geo.js";
import { polaroid, locationPoster, routePoster, sampleImage } from "./poster.js";
import { newId, saveEntry, saveTrip, savePhoto, removeEntry, removeTrip, migrateNumericIds } from "./store.js";
import { syncConfigured, initSync, onStatus, getUser, getStatus, signIn, signUp, signOut, syncNow, photoBlob } from "./sync.js";

const $ = (id) => document.getElementById(id);
const MOODS = [["senang", "😄"], ["tenang", "😌"], ["kagum", "🤩"], ["capek", "😴"], ["sedih", "🥲"]];
const moodEmoji = (k) => (MOODS.find((m) => m[0] === k) || [])[1] || "";
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
const DIRS = ["Utara", "Timur Laut", "Timur", "Tenggara", "Selatan", "Barat Daya", "Barat", "Barat Laut"];
const dirName = (a) => DIRS[Math.round((((a % 360) + 360) % 360) / 45) % 8];
const fmtFull = (t) => new Date(t).toLocaleString("id-ID", { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
const fmtDate = (t) => new Date(t).toLocaleDateString("id-ID", { day: "numeric", month: "short", year: "numeric" });
const fmtDay = (t) => new Date(t).toLocaleDateString("id-ID", { weekday: "long", day: "numeric", month: "long" });
const fmtRange = (a, b) => (b ? (fmtDate(a) === fmtDate(b) ? fmtDate(a) : `${fmtDate(a)} – ${fmtDate(b)}`) : `${fmtDate(a)} – sekarang`);
const coordText = (e) => `${e.lat.toFixed(5)}, ${e.lng.toFixed(5)}`;
const hasLoc = (e) => typeof e.lat === "number" && typeof e.lng === "number";

// ---------- Paspor Surabaya: foto di dekat landmark = dapat stempel ----------
const LANDMARKS = [
  ["Tugu Pahlawan", "🏛️", -7.24585, 112.73782, 450],
  ["Sampoerna", "🏠", -7.23099, 112.73426, 400],
  ["Kapal Selam", "🚢", -7.26553, 112.75029, 400],
  ["Al-Akbar", "🕌", -7.33638, 112.71518, 500],
  ["Suramadu", "🌉", -7.18935, 112.77669, 1500],
  ["KBS", "🦒", -7.29571, 112.73672, 500],
  ["Balai Kota", "🏢", -7.25916, 112.74714, 400],
  ["Jembatan Merah", "🌁", -7.23660, 112.73790, 400],
];
function distM(aLat, aLng, bLat, bLng) {
  const r = Math.PI / 180;
  const x = (bLng - aLng) * r * Math.cos(((aLat + bLat) / 2) * r);
  const y = (bLat - aLat) * r;
  return Math.sqrt(x * x + y * y) * 6371000;
}
const landmarkOf = (e) => (hasLoc(e) ? LANDMARKS.findIndex((l) => distM(e.lat, e.lng, l[2], l[3]) <= l[4]) : -1);
const stampSet = () => new Set(entries.map(landmarkOf).filter((i) => i >= 0));

// ---------- caption 3 gaya ----------
function makeCaption(style, { place, takenAt, mood, tags }) {
  const where = place ? place.split(",")[0] : "sini";
  const h = new Date(takenAt || Date.now()).getHours();
  const time = h < 5 ? "dini hari" : h < 11 ? "pagi" : h < 15 ? "siang" : h < 18 ? "sore" : "malam";
  const tag = tags && tags.length ? tags[0] : null;
  const pick = (a) => a[Math.floor(Math.random() * a.length)];
  const feel = { senang: ["seru", "menyenangkan"], tenang: ["tenang", "damai"], kagum: ["memukau", "bikin kagum"], capek: ["melelahkan tapi berkesan", "capek tapi puas"], sedih: ["sedikit sendu", "penuh rasa"] }[mood] || ["berkesan"];
  if (style === "Santai") return pick([
    `Mampir ke ${where} pas ${time}, vibes-nya ${pick(feel)} banget! ${tag ? "#" + tag + " " : ""}😎`,
    `${time[0].toUpperCase() + time.slice(1)} ini healing dulu di ${where}. Rasanya ${pick(feel)}, wajib balik lagi sih ✨`,
  ]);
  if (style === "Suroboyoan") return pick([
    `Rek, ${time} iki nang ${where} rasane ${pick(["apik pol", "mantep tenan", "josss"])}! Ojok lali mampir lek nang Suroboyo, cak 🔥`,
    `Cak, ${where} ${time}-${time} ngene iki ancen ${pick(["ayu", "nyaman", "rame"])} rek. Gak rugi dolan mrene 😆`,
  ]);
  return pick([
    `Suasana ${time} di ${where} terasa ${pick(feel)}. Momen ini saya abadikan sebagai bagian dari jurnal perjalanan.`,
    `Kunjungan ${time} hari ini ke ${where} memberikan pengalaman yang ${pick(feel)}${tag ? `, terutama soal ${tag}` : ""}.`,
  ]);
}

let entries = [];
let trips = [];
let filter = "all";
const urls = new Map();

// ---------- utilitas UI ----------
let toastTimer;
function toast(msg) {
  const t = $("toast");
  t.textContent = msg;
  t.classList.add("on");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.remove("on"), 2600);
}
function say(msg) {
  $("say").textContent = msg;
  const s = $("mascot").querySelector("svg");
  s.style.animation = "none";
  void s.offsetWidth;
  s.style.animation = "boing .5s, bob 2.4s ease-in-out .5s infinite";
}
function confetti() {
  const c = document.createElement("div");
  c.className = "confetti";
  const col = ["#ff6fae", "#ffc2dc", "#b98cff", "#ff3d8b", "#c8f7dc"];
  c.innerHTML = Array.from({ length: 36 }, (_, i) => `<i style="left:${Math.random() * 100}%;background:${col[i % 5]};animation-delay:${Math.random() * 0.5}s;border-radius:${i % 3 ? 2 : 50}%"></i>`).join("");
  document.body.append(c);
  setTimeout(() => c.remove(), 2300);
}
function modal(html) {
  const m = $("modal");
  m.innerHTML = `<div class="card ol">${html}</div>`;
  m.classList.add("on");
  return m;
}
const closeModal = () => $("modal").classList.remove("on");
function confirmBox(title, body, okLabel, danger) {
  return new Promise((resolve) => {
    const m = modal(`<h3 style="margin-top:0">${esc(title)}</h3><p class="muted">${esc(body)}</p><div class="row"><button class="btn w" data-r="0">Batal</button><button class="btn ${danger ? "danger" : ""}" data-r="1">${esc(okLabel)}</button></div>`);
    m.querySelectorAll("[data-r]").forEach((b) => (b.onclick = () => { closeModal(); resolve(b.dataset.r === "1"); }));
  });
}
function promptBox(title, value, okLabel, placeholder = "") {
  return new Promise((resolve) => {
    const m = modal(`<h3 style="margin-top:0">${esc(title)}</h3><input class="field" id="pv" maxlength="60" placeholder="${esc(placeholder)}" value="${esc(value)}"><div class="row"><button class="btn w" data-r="0">Batal</button><button class="btn" data-r="1">${esc(okLabel)}</button></div>`);
    const input = m.querySelector("#pv");
    setTimeout(() => input.focus(), 50);
    m.querySelectorAll("[data-r]").forEach((b) => (b.onclick = () => { closeModal(); resolve(b.dataset.r === "1" ? input.value.trim() : null); }));
  });
}

// ---------- foto (Blob) ----------
async function blobUrl(key) {
  if (urls.get(key)) return urls.get(key); // "" (belum ada) dicek ulang: bisa saja baru diunduh oleh sinkron
  const b = await db.get("blobs", key);
  const u = b ? URL.createObjectURL(b) : "";
  urls.set(key, u);
  return u;
}
/** URL foto penuh; diunduh dari cloud bila belum ada di perangkat. */
async function photoUrl(id) {
  const key = "photo-" + id;
  if (urls.get(key)) return urls.get(key);
  const b = await photoBlob(id);
  const u = b ? URL.createObjectURL(b) : "";
  if (u) urls.set(key, u);
  return u;
}
const thumbUrl = (id) => urls.get("thumb-" + id) || "";
function dropUrls(id) {
  ["thumb-" + id, "photo-" + id].forEach((k) => {
    if (urls.get(k)) URL.revokeObjectURL(urls.get(k));
    urls.delete(k);
  });
}

// ---------- data ----------
async function reload() {
  entries = (await db.all("entries")).filter((e) => !e.deleted).sort((a, b) => a.takenAt - b.takenAt);
  trips = (await db.all("trips")).filter((t) => !t.deleted).sort((a, b) => b.startTime - a.startTime);
  await Promise.all(entries.map((e) => blobUrl("thumb-" + e.id)));
  renderMapTab();
  renderTrips();
  renderSettings();
  if ($("tab-stats").classList.contains("on")) renderStats();
}
const activeTrip = () => trips.find((t) => !t.endTime);
const tripEntries = (tripId) => entries.filter((e) => e.tripId === tripId);
const tripById = (id) => trips.find((t) => t.id === id);
function tripCover(t) {
  const list = tripEntries(t.id);
  return (list.find((e) => e.id === t.coverId) || list[0] || null);
}

// ---------- tab & lapisan ----------
function showTab(name) {
  document.querySelectorAll(".tab").forEach((t) => t.classList.toggle("on", t.id === "tab-" + name));
  document.querySelectorAll("#nav button").forEach((b) => b.classList.toggle("on", b.dataset.tab === name));
  if (name === "map") setTimeout(() => map.invalidateSize(), 50);
  if (name === "stats") renderStats();
}
document.querySelectorAll("#nav button").forEach((b) => (b.onclick = () => showTab(b.dataset.tab)));

const stack = [];
let ignorePops = 0; // jumlah popstate yang berasal dari popLayer() sendiri
/** Buka layar penuh di atas tab (tombol kembali HP / swipe iPhone ikut menutupnya). */
function pushLayer(title, bodyHtml, { actions = "", onClose } = {}) {
  const el = document.createElement("div");
  el.className = "layer";
  el.innerHTML = `<div class="lhead"><button class="btn w" data-back aria-label="Kembali">←</button><h2>${esc(title)}</h2>${actions}</div><div class="lbody"><div class="inner">${bodyHtml}</div></div>`;
  $("layers").append(el);
  stack.push({ el, onClose });
  history.pushState({ layer: stack.length }, "");
  el.querySelector("[data-back]").onclick = () => popLayer();
  requestAnimationFrame(() => requestAnimationFrame(() => el.classList.add("on")));
  return el;
}
function popLayer(fromHistory = false) {
  const top = stack.pop();
  if (!top) return;
  top.el.classList.remove("on");
  setTimeout(() => top.el.remove(), 350);
  if (top.onClose) top.onClose();
  if (!fromHistory) {
    ignorePops++;
    history.back();
  }
}
window.addEventListener("popstate", () => {
  if (ignorePops > 0) { ignorePops--; return; }
  if ($("modal").classList.contains("on")) closeModal();
  if (stack.length) popLayer(true);
});
const afterOpen = (fn) => setTimeout(fn, 360);

// ---------- peta utama ----------
const map = L.map("map", { zoomControl: false, attributionControl: true }).setView(SURABAYA, 13);
L.tileLayer(TILE_URL, { maxZoom: 19, attribution: ATTRIBUTION, crossOrigin: true }).addTo(map);
const markerLayer = L.layerGroup().addTo(map);
let userMarker = null;

function photoIcon(e) {
  return L.divIcon({ className: "", html: `<div class="mpin"><div class="ph"><img src="${thumbUrl(e.id)}" alt=""></div></div>`, iconSize: [52, 60], iconAnchor: [26, 60] });
}
function numberIcon(n, color) {
  return L.divIcon({
    className: "",
    html: `<svg class="npin" viewBox="0 0 34 44"><path d="M17 43C8 32 2 25 2 17a15 15 0 0 1 30 0c0 8-6 15-15 26z" fill="${color}" stroke="#fff" stroke-width="3"/><text x="17" y="22" font-size="${n > 9 ? 12 : 15}" font-weight="800" font-family="Baloo 2" fill="#fff" text-anchor="middle">${n}</text></svg>`,
    iconSize: [34, 44],
    iconAnchor: [17, 43],
  });
}
const visible = (e) => filter === "all" || (filter.startsWith("t:") ? e.tripId === filter.slice(2) : (e.tags || []).includes(filter.slice(2)));

function renderMapTab() {
  const tagSet = [...new Set(entries.flatMap((e) => e.tags || []))].slice(0, 8);
  const chips = [["all", "Semua"], ...trips.slice(0, 5).map((t) => ["t:" + t.id, t.title]), ...tagSet.map((t) => ["g:" + t, "#" + t])];
  if (!chips.some((c) => c[0] === filter)) filter = "all";
  $("chips").innerHTML = chips.map(([k, l]) => `<button class="chip ${k === filter ? "on" : ""}" data-k="${esc(k)}">${esc(l)}</button>`).join("");
  $("chips").querySelectorAll(".chip").forEach((b) => (b.onclick = () => { filter = b.dataset.k; renderMapTab(); fitVisible(); }));

  markerLayer.clearLayers();
  entries.filter((e) => hasLoc(e) && visible(e)).forEach((e) => {
    L.marker([e.lat, e.lng], { icon: photoIcon(e) }).on("click", () => openSheet(e)).addTo(markerLayer);
  });

  const at = activeTrip();
  const b = $("banner");
  if (at) {
    b.hidden = false;
    b.innerHTML = `<div><b>🚶 ${esc(at.title)}</b>Trip aktif · ${tripEntries(at.id).length} foto</div><button class="btn y sm" id="bannerOpen">Lihat</button>`;
    $("bannerOpen").onclick = () => openTrip(at.id);
  } else b.hidden = true;

  if (!entries.length) say("Belum ada foto nih. Tekan 📷 buat mulai, atau isi data contoh di tab Atur 💕");
  else if (/^(Haii! Memuat|Belum ada foto)/.test($("say").textContent)) say(`Ada ${entries.length} momen di petamu. Ketuk pin fotonya ya! 💕`);
}
function fitVisible() {
  const pts = entries.filter((e) => hasLoc(e) && visible(e)).map((e) => [e.lat, e.lng]);
  if (pts.length === 1) map.flyTo(pts[0], 16);
  else if (pts.length > 1) map.flyToBounds(pts, { padding: [70, 70], maxZoom: 16 });
}
map.on("click", () => $("sheet").classList.remove("on"));

function openSheet(e) {
  const trip = tripById(e.tripId);
  $("sheet").innerHTML = `<div class="grab"></div>
    <div class="photo" style="height:150px"><img src="${thumbUrl(e.id)}" alt=""></div>
    <h3 style="margin:10px 0 0">${esc(e.title || e.place || "Momen tanpa judul")} ${moodEmoji(e.mood)}</h3>
    <div class="tags"><span class="tg m">🕒 ${esc(fmtFull(e.takenAt))}</span>${e.place ? `<span class="tg m">📍 ${esc(e.place)}</span>` : ""}${trip ? `<span class="tg l">🎒 ${esc(trip.title)}</span>` : ""}</div>
    <div class="row"><button class="btn" id="shDetail">Lihat detail</button><button class="btn y" id="shShare">📤 Bagikan</button><button class="btn w" id="shClose" style="flex:0 0 48px;padding:0" aria-label="Tutup">✕</button></div>`;
  $("sheet").classList.add("on");
  $("shDetail").onclick = () => { $("sheet").classList.remove("on"); openDetail(e.id); };
  $("shShare").onclick = () => { $("sheet").classList.remove("on"); openShare({ type: "entry", id: e.id }); };
  $("shClose").onclick = () => $("sheet").classList.remove("on");
  say(e.azimuth != null ? `${e.title || "Foto ini"} menghadap ${dirName(e.azimuth)} 🧭` : `${e.title || "Momen ini"} ✨`);
}

$("btnLocate").onclick = async () => {
  say("Nyari lokasimu dulu… 📡");
  try {
    const p = await currentPosition();
    if (userMarker) userMarker.remove();
    userMarker = L.marker([p.lat, p.lng], { icon: L.divIcon({ className: "", html: '<div class="udot"></div>', iconSize: [18, 18], iconAnchor: [9, 9] }) }).addTo(map);
    map.flyTo([p.lat, p.lng], 16);
    say("Ketemu! Kamu ada di titik biru 📍");
  } catch (_) {
    say("Lokasi belum bisa diambil. Izinkan akses lokasi di Safari ya 🙏");
  }
};
const TIPS = ["Tekan 📳 lalu goyang HP buat buka kamera cepat", "Kumpulin semua stempel Paspor Surabaya ya! 🏅", "Ketuk chip di atas buat filter trip atau tag 🔍","Mulai trip di tab Trip, foto baru otomatis masuk 🎒", "Bagikan trip jadi poster rute ala Google Maps 🗺️", "Pasang ke Layar Utama biar kayak aplikasi beneran 📱"];
let tipIdx = 0;
$("mascot").onclick = () => say(TIPS[tipIdx++ % TIPS.length]);

// ---------- tambah foto ----------
// Tujuan foto berikutnya: null = dari peta; berisi id trip = ditambahkan dari halaman trip
let pickTarget = null;
/** Buka pemilih foto iPhone (Ambil Foto / Galeri). Harus dipanggil langsung dari ketukan. */
function pickPhoto(tripId = null, camera = false) {
  pickTarget = tripId;
  const input = $(camera ? "camPick" : "filePick");
  input.value = "";
  input.click();
}
$("btnAdd").onclick = () => openCamera(null);
$("btnGallery").onclick = () => pickPhoto(null, false);
const onPicked = async (ev) => {
  const file = ev.target.files && ev.target.files[0];
  const tripId = pickTarget;
  pickTarget = null;
  if (file) openEditor({ file, tripId, stay: !!tripId });
  ev.target.value = "";
};
$("filePick").onchange = onPicked;
$("camPick").onchange = onPicked;

// ---------- layar kamera (sama dengan prototipe): kompas, kiblat, lokasi, cahaya ----------
const KAABA = [21.4225, 39.8262];
function qiblaBearing(lat, lng) {
  const r = Math.PI / 180;
  const p1 = lat * r, p2 = KAABA[0] * r, dl = (KAABA[1] - lng) * r;
  const y = Math.sin(dl) * Math.cos(p2);
  const x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
  return (Math.atan2(y, x) / r + 360) % 360;
}
/** Pemandangan kartun Tugu Pahlawan: dipakai bila kamera tidak bisa dibuka (laptop / izin ditolak). */
function cartoonScene() {
  let s = `<rect width="720" height="740" fill="#ffc8dd"/><rect width="720" height="420" fill="#ffd6f0"/><circle cx="560" cy="160" r="50" fill="#ffc2dc" stroke="#5a2346" stroke-width="4"/>`;
  [[80, 90], [300, 60], [480, 110]].forEach((c) => (s += `<g fill="#fff" stroke="#5a2346" stroke-width="3"><ellipse cx="${c[0]}" cy="${c[1]}" rx="44" ry="20"/><ellipse cx="${c[0] + 30}" cy="${c[1] - 10}" rx="28" ry="18"/></g>`));
  s += `<path d="M340 420L352 150 360 120 368 150 380 420Z" fill="#fff" stroke="#5a2346" stroke-width="4"/><rect x="300" y="410" width="120" height="30" fill="#e7e5e4" stroke="#5a2346" stroke-width="4"/>`;
  [60, 170, 520, 630].forEach((x, i) => (s += `<rect x="${x}" y="${300 + (i % 2) * 30}" width="80" height="${120 - (i % 2) * 30}" fill="${["#b98cff", "#ff6fae", "#ff3d8b", "#5b8cff"][i]}" stroke="#5a2346" stroke-width="4"/>`));
  return s + `<rect y="440" width="720" height="300" fill="#c8f7dc" stroke="#5a2346" stroke-width="4"/>`;
}
function compassSvg(hd, qibla) {
  let s = `<circle cx="100" cy="100" r="90" fill="rgba(255,255,255,.85)" stroke="#5a2346" stroke-width="4"/><g transform="rotate(${-hd} 100 100)">`;
  for (let i = 0; i < 36; i++) s += `<line x1="100" y1="14" x2="100" y2="${i % 9 ? 22 : 30}" stroke="#5a2346" stroke-width="${i % 9 ? 2 : 4}" stroke-linecap="round" transform="rotate(${i * 10} 100 100)"/>`;
  ["U", "T", "S", "B"].forEach((l, i) => (s += `<text x="100" y="52" fill="${i ? "#5a2346" : "#ff3d8b"}" font-size="20" font-family="Baloo 2" font-weight="800" text-anchor="middle" transform="rotate(${i * 90} 100 100)">${l}</text>`));
  s += `<text x="100" y="72" font-size="16" text-anchor="middle" transform="rotate(${qibla} 100 100)">🕋</text></g>`;
  return s + `<path d="M100 2l10 20h-20z" fill="#b98cff" stroke="#5a2346" stroke-width="3" stroke-linejoin="round"/><circle cx="100" cy="100" r="6" fill="#5a2346"/>`;
}
async function sceneBlob() {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 720 740" width="1080" height="1110">${cartoonScene()}</svg>`;
  const img = await loadImage(new Blob([svg], { type: "image/svg+xml" }));
  const c = document.createElement("canvas");
  c.width = 1080; c.height = 1110;
  c.getContext("2d").drawImage(img, 0, 0, 1080, 1110);
  return new Promise((r) => c.toBlob(r, "image/jpeg", 0.92));
}

/** Kamera di dalam aplikasi: video kamera belakang + kompas berputar mengikuti arah HP. */
function openCamera(tripId = null) {
  // Izin kompas (iPhone) dan kamera harus diminta langsung dari ketukan pengguna
  let orientPerm = Promise.resolve("granted");
  if (typeof DeviceOrientationEvent !== "undefined" && typeof DeviceOrientationEvent.requestPermission === "function") {
    orientPerm = DeviceOrientationEvent.requestPermission().catch(() => "denied");
  }
  const streamP = navigator.mediaDevices && navigator.mediaDevices.getUserMedia
    ? navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: "environment" }, width: { ideal: 1920 }, height: { ideal: 1080 } }, audio: false })
    : Promise.reject(new Error("no camera"));

  let stream = null, closed = false, hd = 0, sensor = false, qibla = 294, pos = null, place = "", lightTimer = null, raf = 0;
  const onOri = (e) => {
    let h = null;
    if (typeof e.webkitCompassHeading === "number") h = e.webkitCompassHeading; // iPhone
    else if (e.absolute && e.alpha != null) h = 360 - e.alpha; // Android Chrome
    if (h == null) return;
    sensor = true;
    hd = h;
    paint();
  };
  const el = pushLayer("Kamera", "", {
    onClose: () => {
      closed = true;
      if (stream) stream.getTracks().forEach((t) => t.stop());
      window.removeEventListener("deviceorientationabsolute", onOri);
      window.removeEventListener("deviceorientation", onOri);
      clearInterval(lightTimer);
    },
  });
  el.classList.add("camlayer");
  el.innerHTML = `<div class="cam">
    <svg class="scene" viewBox="0 0 720 740" preserveAspectRatio="xMidYMid slice">${cartoonScene()}</svg>
    <video playsinline muted autoplay hidden></video>
    <svg class="compass" viewBox="0 0 200 200"></svg>
    <div class="ctop"><span class="pill" data-k="place">📍 Mencari lokasi…</span><span class="pill" data-k="dir">🧭 Utara 0°</span><span class="pill" data-k="light">☀️ Terang</span></div>
    <button class="btn w cback" aria-label="Kembali">←</button>
    <div class="camb"><span class="pill" data-k="qibla">🕋 294°</span><button class="shut" aria-label="Jepret"></button><span class="pill" data-k="hint">↔ geser</span></div>
    <div class="cflash"></div>
    <div class="cpolar"><div class="pph"></div><span></span></div>
  </div>`;
  const q = (s) => el.querySelector(s);
  const pill = (k, t) => (q(`[data-k="${k}"]`).textContent = t);
  const cam = q(".cam"), video = q("video"), scene = q(".scene");
  q(".cback").onclick = () => popLayer();

  function paint() {
    cancelAnimationFrame(raf);
    raf = requestAnimationFrame(() => {
      const a = ((hd % 360) + 360) % 360;
      q(".compass").innerHTML = compassSvg(a, qibla);
      pill("dir", `🧭 ${dirName(a)} ${Math.round(a)}°`);
      if (!stream) scene.style.transform = `translateX(${-(((hd + 180) % 360) - 180) * 1.2}px)`;
    });
  }
  paint();

  // Tanpa sensor kompas (laptop): geser layar ke kiri/kanan untuk memutar arah, seperti prototipe
  let dragX = null, hd0 = 0;
  cam.onpointerdown = (e) => { if (sensor || e.target.closest("button")) return; dragX = e.clientX; hd0 = hd; cam.setPointerCapture(e.pointerId); };
  cam.onpointermove = (e) => { if (dragX === null) return; hd = hd0 - (e.clientX - dragX) * 0.6; paint(); };
  cam.onpointerup = () => (dragX = null);

  orientPerm.then((r) => {
    if (r !== "granted" || closed) return;
    window.addEventListener("deviceorientationabsolute", onOri);
    window.addEventListener("deviceorientation", onOri);
    setTimeout(() => { if (sensor && !closed) pill("hint", "🧭 sensor"); }, 1200);
  });

  streamP.then((s) => {
    if (closed) { s.getTracks().forEach((t) => t.stop()); return; }
    stream = s;
    video.srcObject = s;
    video.hidden = false;
    scene.style.display = "none";
    video.play().catch(() => {});
    // Perkiraan cahaya dari kecerahan gambar kamera (browser tidak punya akses sensor cahaya)
    const c = document.createElement("canvas");
    c.width = c.height = 24;
    const g = c.getContext("2d", { willReadFrequently: true });
    lightTimer = setInterval(() => {
      if (!video.videoWidth) return;
      g.drawImage(video, 0, 0, 24, 24);
      const d = g.getImageData(0, 0, 24, 24).data;
      let sum = 0;
      for (let i = 0; i < d.length; i += 4) sum += 0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2];
      const lum = sum / (d.length / 4);
      pill("light", lum < 45 ? "🌙 Gelap" : lum < 100 ? "⛅ Redup" : "☀️ Terang");
    }, 1000);
  }).catch(() => {
    if (!closed) say("Kamera belum diizinkan, jadi pakai mode kartun dulu ya 🎨");
  });

  currentPosition().then(async (p) => {
    if (closed) return;
    pos = p;
    qibla = qiblaBearing(p.lat, p.lng);
    pill("qibla", `🕋 ${Math.round(qibla)}°`);
    paint();
    const name = await reverseGeocode(p.lat, p.lng);
    if (closed) return;
    place = name || "";
    pill("place", `📍 ${place ? place.split(",")[0] : coordText(p)}`);
  }).catch(() => { if (!closed) pill("place", "📍 Lokasi belum ada"); });

  q(".shut").onclick = async () => {
    const btn = q(".shut");
    if (btn.disabled) return;
    btn.disabled = true;
    q(".cflash").style.opacity = 1;
    let blob;
    try {
      if (stream && video.videoWidth) {
        const c = document.createElement("canvas");
        c.width = video.videoWidth;
        c.height = video.videoHeight;
        c.getContext("2d").drawImage(video, 0, 0);
        blob = await new Promise((r) => c.toBlob(r, "image/jpeg", 0.92));
      } else blob = await sceneBlob();
    } catch (_) {
      btn.disabled = false;
      q(".cflash").style.opacity = 0;
      toast("Gagal menjepret. Coba lagi 🙏");
      return;
    }
    const url = URL.createObjectURL(blob);
    setTimeout(() => {
      q(".cflash").style.opacity = 0;
      q(".pph").style.backgroundImage = `url(${url})`;
      q(".cpolar span").textContent = (place ? place.split(",")[0] : "Momen baru") + " ✨";
      q(".cpolar").classList.add("on");
    }, 150);
    const file = new File([blob], `snapmap-${Date.now()}.jpg`, { type: "image/jpeg" });
    const heading = Math.round(((hd % 360) + 360) % 360);
    setTimeout(() => {
      popLayer();
      setTimeout(() => openEditor({ file, tripId, stay: !!tripId, azimuth: heading, lat: pos && pos.lat, lng: pos && pos.lng, place: place || undefined }), 380);
    }, 1300);
  };
}

// ---------- goyang HP = kamera (akselerometer, ambang 2,7 G seperti versi Android) ----------
let shakeOn = false;
let lastShake = 0;
function shakeUi() {
  const a = $("app");
  a.classList.remove("shake");
  void a.offsetWidth;
  a.classList.add("shake");
  if (navigator.vibrate) try { navigator.vibrate(80); } catch (_) {}
}
function onMotion(ev) {
  const g = ev.accelerationIncludingGravity;
  if (!g || g.x == null) return;
  const gForce = Math.sqrt(g.x * g.x + g.y * g.y + g.z * g.z) / 9.81;
  if (gForce < 2.7 || Date.now() - lastShake < 1500 || stack.length || $("modal").classList.contains("on")) return;
  lastShake = Date.now();
  shakeUi();
  // Browser hanya mengizinkan kamera dibuka dari ketukan, jadi tampilkan tombol besar
  const m = modal(`<svg viewBox="0 0 74 84" width="80" height="90"><use href="#snappy"/></svg><h3 style="margin:4px 0">HP-mu digoyang! 📳</h3><p class="muted">Mau langsung motret momen ini?</p><div class="row"><button class="btn w" data-r="0">Nanti</button><button class="btn o" data-r="1">📷 Buka kamera</button></div>`);
  m.querySelector('[data-r="0"]').onclick = closeModal;
  m.querySelector('[data-r="1"]').onclick = () => { closeModal(); openCamera(null); };
}
$("btnShake").onclick = async () => {
  shakeUi();
  if (shakeOn) { say("Goyang HP-mu kencang, kamera langsung siap 📳"); return; }
  try {
    // iPhone (iOS 13+) wajib minta izin sensor gerak dari ketukan pengguna
    if (typeof DeviceMotionEvent !== "undefined" && typeof DeviceMotionEvent.requestPermission === "function") {
      if ((await DeviceMotionEvent.requestPermission()) !== "granted") throw new Error("denied");
    }
    if (typeof DeviceMotionEvent === "undefined") throw new Error("none");
    window.addEventListener("devicemotion", onMotion);
    shakeOn = true;
    say("Sensor goyang aktif! Goyang HP buat buka kamera cepat 📳");
  } catch (_) {
    say("Sensor gerak tidak tersedia di browser ini. Pakai tombol 📷 ya");
  }
};

/**
 * Editor entri. Mode baru: { file, tripId?, stay? } → baca EXIF, kecilkan foto, cari lokasi.
 * stay = tetap di halaman trip setelah simpan. Mode edit: { id }.
 */
async function openEditor({ file, id, tripId, stay, azimuth, lat, lng, place }) {
  const editing = id != null ? entries.find((e) => e.id === id) : null;
  const at = activeTrip();
  const draft = editing
    ? { ...editing, tags: [...(editing.tags || [])] }
    : { title: "", note: "", mood: "tenang", tags: [], tripId: tripId || (at ? at.id : null), takenAt: Date.now() };
  let newPhoto = null;
  let newThumb = null;
  let previewUrl = editing ? await photoUrl(editing.id) : "";

  const el = pushLayer(editing ? "Edit entri" : "Entri baru", `
    <div class="photo" style="height:240px" id="edPhoto">${previewUrl ? `<img src="${previewUrl}" alt="">` : '<div style="display:grid;place-items:center;height:100%"><div class="spinner"></div></div>'}</div>
    <div class="locrow"><span class="txt" id="edLoc">📍 Mencari lokasi…</span><button class="btn w sm" id="edGps">📡 GPS</button><button class="btn w sm" id="edPick">🗺️ Pilih</button></div>
    <div class="edmap" id="edMap" hidden><div id="edMapIn"></div><span class="edmap-hint">Ketuk untuk ubah lokasi</span></div>
    <input class="field" id="edTitle" maxlength="80" placeholder="Judul momen (mis. Sore di Tugu Pahlawan)">
    <textarea class="field" id="edNote" maxlength="1000" placeholder="Ceritain momen ini…"></textarea>
    <div class="seg" id="edStyle"><button class="on">Formal</button><button>Santai</button><button>Suroboyoan</button></div>
    <button class="btn y full" id="edAi" style="margin-bottom:6px">✨ Buatkan caption</button>
    <h3>Mood</h3><div class="moods" id="edMoods">${MOODS.map(([k, e]) => `<button data-m="${k}" aria-label="${k}">${e}</button>`).join("")}</div>
    <h3>Trip</h3><select class="field" id="edTrip"><option value="">Tanpa trip</option>${trips.map((t) => `<option value="${t.id}">${esc(t.title)}${t.endTime ? "" : " (aktif)"}</option>`).join("")}</select>
    <h3>Tag</h3><div class="tags" id="edTags"></div>
    <div class="row" style="margin-bottom:16px"><input class="field" id="edTagIn" maxlength="24" placeholder="tambah tag, mis. kuliner" style="flex:1;margin:0"><button class="btn l" id="edTagAdd" style="flex:0 0 auto">＋</button></div>
    <button class="btn full" id="edSave" ${editing ? "" : "disabled"}>💾 Simpan entri</button>`,
    { onClose: () => edMap && edMap.remove() });
  let edMap = null; // peta kecil pratinjau lokasi, dibuat saat lokasi pertama kali ada
  let edMarker = null;

  const q = (s) => el.querySelector(s);
  q("#edTitle").value = draft.title || "";
  q("#edNote").value = draft.note || "";
  q("#edTrip").value = draft.tripId ?? "";
  const paintMood = () => q("#edMoods").querySelectorAll("button").forEach((b) => b.classList.toggle("on", b.dataset.m === draft.mood));
  q("#edMoods").querySelectorAll("button").forEach((b) => (b.onclick = () => { draft.mood = b.dataset.m; paintMood(); }));
  paintMood();
  const paintTags = () => {
    q("#edTags").innerHTML = draft.tags.length ? draft.tags.map((t, i) => `<span class="tg">#${esc(t)}<button data-i="${i}" aria-label="Hapus tag">✕</button></span>`).join("") : '<span class="muted">Belum ada tag</span>';
    q("#edTags").querySelectorAll("button").forEach((b) => (b.onclick = () => { draft.tags.splice(+b.dataset.i, 1); paintTags(); }));
  };
  const addTag = () => {
    const t = q("#edTagIn").value.trim().toLowerCase().replace(/^#/, "");
    if (t && !draft.tags.includes(t)) draft.tags.push(t);
    q("#edTagIn").value = "";
    paintTags();
  };
  // Caption otomatis 3 gaya (di web dibuat dari tempat, waktu, mood & tag; versi Android memakai Gemini)
  let capStyle = "Formal";
  q("#edStyle").querySelectorAll("button").forEach((b) => (b.onclick = () => {
    capStyle = b.textContent;
    q("#edStyle").querySelectorAll("button").forEach((x) => x.classList.toggle("on", x === b));
  }));
  q("#edAi").onclick = () => {
    const btn = q("#edAi");
    const txt = makeCaption(capStyle, { place: draft.place, takenAt: draft.takenAt, mood: draft.mood, tags: draft.tags });
    if (!q("#edTitle").value.trim() && draft.place) q("#edTitle").value = draft.place.split(",")[0];
    btn.disabled = true;
    btn.textContent = "🤔 Mikir dulu…";
    q("#edNote").value = "";
    let i = 0;
    setTimeout(() => {
      btn.textContent = "✍️ Nulis…";
      const iv = setInterval(() => {
        q("#edNote").value = txt.slice(0, (i += 2));
        if (i >= txt.length) {
          clearInterval(iv);
          btn.disabled = false;
          btn.textContent = "✨ Bikin ulang";
          toast(`Caption gaya ${capStyle} siap! Bisa diedit sesukamu ✍️`);
        }
      }, 22);
    }, 600);
  };
  q("#edTagAdd").onclick = addTag;
  q("#edTagIn").onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); addTag(); } };
  paintTags();

  const pinHtml = () => `<div class="mpin"><div class="ph">${previewUrl ? `<img src="${previewUrl}" alt="">` : ""}</div></div>`;
  const paintMap = () => {
    const box = q("#edMap");
    if (!hasLoc(draft)) { box.hidden = true; return; }
    box.hidden = false;
    const ll = [draft.lat, draft.lng];
    const icon = L.divIcon({ className: "", html: pinHtml(), iconSize: [52, 60], iconAnchor: [26, 60] });
    if (!edMap) {
      edMap = L.map(q("#edMapIn"), { zoomControl: false, attributionControl: false, dragging: false, scrollWheelZoom: false, doubleClickZoom: false, touchZoom: false, boxZoom: false, keyboard: false, tap: false })
        .setView(ll, 16);
      L.tileLayer(TILE_URL, { maxZoom: 19, crossOrigin: true }).addTo(edMap);
      edMarker = L.marker(ll, { icon, interactive: false }).addTo(edMap);
      // layer masih beranimasi masuk → ukur ulang setelah tampil
      setTimeout(() => edMap && edMap.invalidateSize() && edMap.setView([draft.lat, draft.lng], 16), 400);
    } else {
      edMarker.setLatLng(ll).setIcon(icon);
      edMap.invalidateSize();
      edMap.setView(ll, 16);
    }
  };
  const paintLoc = (msg) => {
    q("#edLoc").textContent = msg || (hasLoc(draft) ? `📍 ${draft.place || coordText(draft)}` : "📍 Belum ada lokasi");
    paintMap();
  };
  let locToken = 0; // pilihan terbaru menang (GPS yang lambat tidak menimpa lokasi yang dipilih manual)
  const setLoc = async (lat, lng, source, knownName) => {
    locToken++;
    draft.lat = lat;
    draft.lng = lng;
    draft.place = knownName || null;
    if (knownName) return paintLoc();
    paintLoc(`📍 ${coordText(draft)} (${source})`);
    const name = await reverseGeocode(lat, lng);
    if (draft.lat === lat && draft.lng === lng) {
      draft.place = name;
      paintLoc();
    }
  };
  const tryGps = async () => {
    const token = ++locToken;
    paintLoc("📡 Mengambil GPS…");
    try {
      const p = await currentPosition();
      if (token === locToken) await setLoc(p.lat, p.lng, "GPS");
    } catch (e) {
      if (token === locToken) paintLoc(e && e.code === 1
        ? "📍 GPS belum diizinkan. Ketik tempatnya lewat 🗺️ Pilih ya"
        : "📍 Sinyal GPS belum dapat. Tekan 📡 GPS lagi atau 🗺️ Pilih");
    }
  };
  q("#edGps").onclick = tryGps;
  q("#edPick").onclick = () => {
    locToken++; // batalkan GPS otomatis yang mungkin masih berjalan
    openPicker(hasLoc(draft) ? draft : null, (p) => setLoc(p.lat, p.lng, "peta", p.name));
  };
  q("#edMap").onclick = () => q("#edPick").click();

  if (editing) paintLoc();
  else {
    // Proses foto baru: EXIF (tanggal/GPS/arah) lalu kecilkan supaya hemat memori
    try {
      const exif = await readExif(file);
      if (exif.takenAt) draft.takenAt = exif.takenAt;
      if (exif.azimuth != null) draft.azimuth = exif.azimuth;
      else if (azimuth != null) draft.azimuth = azimuth; // arah kompas saat dijepret di layar kamera
      [newPhoto, newThumb] = await Promise.all([resize(file, 1600, 0.85), resize(file, 320, 0.8, true)]);
      previewUrl = URL.createObjectURL(newPhoto);
      q("#edPhoto").innerHTML = `<img src="${previewUrl}" alt="">`;
      q("#edSave").disabled = false;
      if (exif.lat != null) await setLoc(exif.lat, exif.lng, "dari foto");
      else if (lat != null) await setLoc(lat, lng, "GPS kamera", place);
      else if (!exif.takenAt || Date.now() - exif.takenAt < 30 * 60 * 1000) await tryGps(); // baru dipotret → pakai GPS sekarang
      else paintLoc("📍 Foto lama tanpa lokasi. Pilih di peta ya");
    } catch (_) {
      toast("Foto ini tidak bisa dibuka. Coba foto lain 🙏");
      popLayer();
      return;
    }
  }

  q("#edSave").onclick = async () => {
    q("#edSave").disabled = true;
    const tripVal = q("#edTrip").value;
    const obj = {
      ...draft,
      title: q("#edTitle").value.trim(),
      note: q("#edNote").value.trim(),
      tripId: tripVal || null,
      updatedAt: Date.now(),
    };
    if (!editing) obj.createdAt = Date.now();
    const stampsBefore = stampSet();
    try {
      if (!editing) {
        // Foto disimpan sebelum entri, supaya sinkron tidak pernah mengirim entri tanpa foto
        obj.id = newId();
        await savePhoto(obj.id, newPhoto, newThumb);
      }
      await saveEntry(obj);
      if (!editing) URL.revokeObjectURL(previewUrl);
      await reload();
      popLayer();
      // Foto pertama di dekat landmark → stempel paspor baru
      const li = landmarkOf(obj);
      if (li >= 0 && !stampsBefore.has(li)) setTimeout(() => showStamp(li), 500);
      if (!editing && stay) {
        confetti();
        toast(obj.place ? `Ditambahkan ke trip · ${obj.place} 💕` : "Ditambahkan ke trip 💕");
        refreshTop();
      } else if (!editing) {
        confetti();
        toast(obj.place ? `Tersimpan di ${obj.place} 💕` : "Momen tersimpan 💕");
        showTab("map");
        if (hasLoc(obj)) setTimeout(() => map.flyTo([obj.lat, obj.lng], 16), 400);
      } else {
        toast("Perubahan disimpan ✨");
        refreshTop();
      }
    } catch (_) {
      q("#edSave").disabled = false;
      toast("Gagal menyimpan. Penyimpanan penuh? 😢");
    }
  };
}

/**
 * Pemilih lokasi: ketik nama tempat (saran muncul otomatis), pakai GPS, atau geser peta;
 * pin di tengah = lokasi terpilih.
 */
function openPicker(start, onPick) {
  const el = pushLayer("Pilih lokasi", `
    <form class="row" id="pkForm" style="margin-bottom:10px"><input class="field" id="pkQ" type="search" enterkeyhint="search" autocomplete="off" placeholder="Ketik tempat, mis. ITS, Tunjungan Plaza" style="flex:1;margin:0"><button class="btn l" type="submit" style="flex:0 0 auto">🔍</button><button class="btn y" type="button" id="pkGps" style="flex:0 0 auto" aria-label="Lokasi saya">📡</button></form>
    <div id="pkRes"></div>
    <p class="muted" id="pkHint" style="margin:0 0 8px">Ketik nama tempat, tekan 📡 untuk lokasimu sekarang, atau geser peta sampai pin 📍 pas.</p>
    <div style="position:relative;height:52vh" class="smap"><div id="pkMap" style="position:absolute;inset:0"></div><div class="center-pin">📍</div></div>
    <p id="pkName" style="font-weight:800;margin:10px 0 0"></p>
    <button class="btn full" id="pkOk" style="margin-top:10px">Pakai lokasi ini</button>`);
  const q = (s) => el.querySelector(s);
  let m;
  let chosen = null; // hasil pencarian yang dipilih; batal jika peta digeser lagi
  const near = () => (m ? m.getCenter() : start || { lat: SURABAYA[0], lng: SURABAYA[1] });
  const showList = (list, emptyMsg) => {
    q("#pkRes").innerHTML = list.length
      ? `<div class="sugg">${list.map((p, i) => `<button type="button" data-i="${i}"><span class="ic">📍</span><span><b>${esc(p.name)}</b><small>${esc(p.detail)}</small></span></button>`).join("")}</div>`
      : `<p class="muted">${emptyMsg}</p>`;
    q("#pkRes").querySelectorAll("[data-i]").forEach((b) => (b.onclick = () => {
      const p = list[+b.dataset.i];
      chosen = p;
      q("#pkQ").value = p.name;
      q("#pkQ").blur();
      q("#pkRes").innerHTML = "";
      q("#pkName").textContent = "📍 " + p.name;
      if (m) m.setView([p.lat, p.lng], 17);
    }));
  };
  const gotoGps = async (quiet) => {
    if (!quiet) q("#pkName").textContent = "📡 Mencari lokasimu…";
    try {
      const p = await currentPosition();
      chosen = null;
      if (m) m.setView([p.lat, p.lng], 17);
      q("#pkName").textContent = "📍 Lokasimu sekarang";
    } catch (e) {
      if (!quiet) q("#pkName").textContent = e && e.code === 1
        ? "GPS belum diizinkan. Ketik nama tempat atau geser peta ya"
        : "Sinyal GPS belum dapat. Coba lagi atau ketik nama tempat";
    }
  };
  afterOpen(() => {
    m = L.map(q("#pkMap"), { zoomControl: false }).setView(start ? [start.lat, start.lng] : map.getCenter(), start ? 17 : map.getZoom());
    L.tileLayer(TILE_URL, { maxZoom: 19, attribution: ATTRIBUTION, crossOrigin: true }).addTo(m);
    m.on("dragstart zoomstart", (ev) => {
      if (ev.type === "dragstart" && chosen) { chosen = null; q("#pkName").textContent = ""; }
    });
    if (!start) gotoGps(true); // belum ada lokasi → langsung arahkan ke posisimu (diam-diam bila GPS ditolak)
  });
  q("#pkGps").onclick = () => gotoGps(false);

  // Saran otomatis sambil mengetik: tunggu jeda 350 ms, minimal 3 huruf, batalkan permintaan lama
  let typeTimer = 0;
  let pending = null;
  q("#pkQ").oninput = () => {
    clearTimeout(typeTimer);
    const text = q("#pkQ").value.trim();
    if (text.length < 3) { if (pending) pending.abort(); q("#pkRes").innerHTML = ""; return; }
    typeTimer = setTimeout(async () => {
      if (pending) pending.abort();
      pending = new AbortController();
      const mine = pending;
      try {
        const list = await suggestPlaces(text, near(), mine.signal);
        if (mine === pending && q("#pkQ").value.trim() === text) showList(list, "Belum ketemu… lanjut ketik atau tekan 🔍");
      } catch (err) {
        if (err.name !== "AbortError" && mine === pending) q("#pkRes").innerHTML = "";
      }
    }, 350);
  };
  // Enter / 🔍 = pencarian lengkap (Nominatim) sebagai cadangan bila saran tidak cocok
  q("#pkForm").onsubmit = async (ev) => {
    ev.preventDefault();
    clearTimeout(typeTimer);
    if (pending) pending.abort();
    const text = q("#pkQ").value.trim();
    if (!text) return;
    q("#pkQ").blur();
    q("#pkRes").innerHTML = '<div class="spinner" style="margin:10px auto"></div>';
    try {
      showList(await searchPlaces(text), "Tempat tidak ditemukan. Coba nama lain atau geser peta.");
    } catch (_) {
      q("#pkRes").innerHTML = '<p class="muted">Pencarian gagal. Cek internet lalu coba lagi.</p>';
    }
  };
  q("#pkOk").onclick = () => {
    if (!m) return;
    const c = m.getCenter();
    popLayer();
    onPick(chosen ? { lat: chosen.lat, lng: chosen.lng, name: chosen.name } : { lat: c.lat, lng: c.lng });
  };
}

// ---------- detail entri ----------
let refreshTop = () => {};
async function openDetail(id) {
  const e = entries.find((x) => x.id === id);
  if (!e) return;
  const photo = await photoUrl(id);
  const trip = tripById(e.tripId);
  const el = pushLayer(e.title || e.place || "Momen tanpa judul", `
    <div class="photo" style="height:320px"><img src="${photo}" alt=""></div>
    <h2 style="margin-top:14px">${esc(e.title || e.place || "Momen tanpa judul")} ${moodEmoji(e.mood)}</h2>
    ${e.note ? `<p style="white-space:pre-wrap;margin-top:0">${esc(e.note)}</p>` : ""}
    <div class="tags">
      <span class="tg m">🕒 ${esc(fmtFull(e.takenAt))}</span>
      ${e.place ? `<span class="tg m">📍 ${esc(e.place)}</span>` : ""}
      ${hasLoc(e) ? `<span class="tg">🌐 ${coordText(e)}</span>` : ""}
      ${e.azimuth != null ? `<span class="tg">🧭 ${dirName(e.azimuth)}</span>` : ""}
      ${trip ? `<span class="tg l">🎒 ${esc(trip.title)}</span>` : ""}
      ${(e.tags || []).map((t) => `<span class="tg">#${esc(t)}</span>`).join("")}
    </div>
    ${hasLoc(e) ? '<div class="mini" id="dtMap"></div>' : ""}
    <div class="row" style="margin-top:16px"><button class="btn" id="dtShare">📤 Bagikan</button><button class="btn y" id="dtEdit">✏️ Edit</button></div>
    <div class="row" style="margin-top:10px">${hasLoc(e) ? '<button class="btn w" id="dtMapBtn">🗺️ Buka di peta</button>' : ""}${trip ? '<button class="btn w" id="dtCover">⭐ Jadikan sampul</button>' : ""}<button class="btn danger" id="dtDel">🗑️ Hapus</button></div>`);
  const q = (s) => el.querySelector(s);
  if (hasLoc(e)) afterOpen(() => {
    const m = L.map(q("#dtMap"), { zoomControl: false, dragging: false, scrollWheelZoom: false, doubleClickZoom: false, touchZoom: false, boxZoom: false, keyboard: false }).setView([e.lat, e.lng], 16);
    L.tileLayer(TILE_URL, { maxZoom: 19, attribution: ATTRIBUTION, crossOrigin: true }).addTo(m);
    L.marker([e.lat, e.lng], { icon: photoIcon(e) }).addTo(m);
  });
  q("#dtShare").onclick = () => openShare({ type: "entry", id });
  q("#dtEdit").onclick = () => {
    refreshTop = () => { refreshTop = () => {}; popLayer(); setTimeout(() => openDetail(id), 380); };
    openEditor({ id });
  };
  if (q("#dtMapBtn")) q("#dtMapBtn").onclick = () => {
    while (stack.length) popLayer();
    showTab("map");
    setTimeout(() => { map.flyTo([e.lat, e.lng], 17); openSheet(e); }, 450);
  };
  if (q("#dtCover")) q("#dtCover").onclick = async () => {
    await saveTrip({ ...trip, coverId: id });
    await reload();
    toast("Sampul trip diganti ⭐");
  };
  q("#dtDel").onclick = async () => {
    if (!(await confirmBox("Hapus momen ini?", "Foto dan catatannya akan hilang dari perangkat ini.", "Hapus", true))) return;
    await removeEntry(id);
    dropUrls(id);
    await reload();
    popLayer();
    toast("Momen dihapus");
  };
}

// ---------- trip ----------
function renderTrips() {
  const at = activeTrip();
  const body = $("tripsBody");
  body.innerHTML = `<h2>Trip kamu 🎒</h2>
    <button class="btn o full" id="tpNew" style="margin-bottom:16px">＋ Mulai trip baru</button>
    ${trips.length ? trips.map((t) => {
      const list = tripEntries(t.id);
      const cover = tripCover(t);
      const km = pathM(list.filter(hasLoc));
      return `<button class="trip ol" data-id="${t.id}"><div class="cv">${cover ? `<img src="${thumbUrl(cover.id)}" alt="">` : ""}${t.endTime ? "" : '<span class="act">● AKTIF</span>'}</div>
        <div class="bd"><b>${esc(t.title)}</b><span class="muted">${esc(fmtRange(t.startTime, t.endTime))}</span>
        <div class="st"><span>📷 ${list.length} foto</span>${km > 0 ? `<span>📏 ${kmText(km)}</span>` : ""}</div></div></button>`;
    }).join("") : `<div class="empty card ol"><svg viewBox="0 0 74 84"><use href="#snappy"/></svg><h3>Belum ada trip</h3><p class="muted">Mulai trip, lalu setiap foto baru otomatis masuk ke trip itu.</p></div>`}
    ${passportHtml()}`;
  if ($("tpNew")) $("tpNew").onclick = startTrip;
  body.querySelectorAll(".trip").forEach((b) => (b.onclick = () => openTrip(b.dataset.id)));
}
function passportHtml(fresh = -1) {
  const got = stampSet();
  return `<div class="card ol"><h3 style="margin:0">🏅 Paspor Surabaya <span style="float:right">${got.size}/${LANDMARKS.length}</span></h3>
    <div class="muted" style="font-size:13px">Foto di dekat landmark = dapat stempel</div>
    <div class="stamps">${LANDMARKS.map((l, i) => `<div class="stamp ${got.has(i) ? "got" : ""} ${i === fresh ? "new" : ""}"><i>${got.has(i) ? l[1] : "?"}</i>${esc(l[0])}</div>`).join("")}</div></div>`;
}
function showStamp(i) {
  const l = LANDMARKS[i];
  confetti();
  const m = modal(`<div style="text-align:center"><svg viewBox="0 0 74 84" width="90" height="100"><use href="#snappy"/></svg><h2 style="margin:4px 0">Stempel baru!</h2><div style="font-weight:700">${esc(l[0])} masuk Paspor Surabaya ${l[1]}</div><div style="height:14px"></div><button class="btn y" id="okStamp">Yay, lucu banget! 💕</button></div>`);
  m.querySelector("#okStamp").onclick = () => {
    closeModal();
    showTab("trips");
    const box = $("tripsBody").querySelector(".stamps");
    if (box) box.parentElement.outerHTML = passportHtml(i);
    toast(`Stempel ${l[0]} ditempel! ${l[1]}`);
  };
}

// ---------- statistik ----------
function renderStats() {
  const body = $("statsBody");
  if (!body) return;
  const km = trips.reduce((s, t) => s + pathM(tripEntries(t.id).filter(hasLoc)), 0);
  const kpi = [[entries.length, "📸 Foto", "#ffd6ea"], [trips.length, "🎒 Trip", "#eadcff"], [stampSet().size, "🏅 Stempel", "#ffe4ef"], [km / 1000, "📏 km jalan", "#c7d7ff"]];
  // foto per bulan, 6 bulan terakhir
  const now = new Date();
  const months = Array.from({ length: 6 }, (_, k) => {
    const d = new Date(now.getFullYear(), now.getMonth() - 5 + k, 1);
    const n = entries.filter((e) => { const t = new Date(e.takenAt); return t.getFullYear() === d.getFullYear() && t.getMonth() === d.getMonth(); }).length;
    return [d.toLocaleDateString("id-ID", { month: "short" }).replace(".", ""), n];
  });
  const maxM = Math.max(1, ...months.map((m) => m[1]));
  const tagCount = {};
  entries.forEach((e) => (e.tags || []).forEach((t) => (tagCount[t] = (tagCount[t] || 0) + 1)));
  const tags = Object.entries(tagCount).sort((a, b) => b[1] - a[1]).slice(0, 5);
  const dirs = new Array(8).fill(0);
  entries.forEach((e) => { if (e.azimuth != null) dirs[Math.round((((e.azimuth % 360) + 360) % 360) / 45) % 8]++; });
  const maxD = Math.max(...dirs);
  let rose = `<circle cx="60" cy="60" r="54" fill="#fff" stroke="#5a2346" stroke-width="3"/>`;
  dirs.forEach((v, i) => {
    const R = 10 + (maxD ? v / maxD : 0) * 40;
    rose += `<path d="M60 60L${60 - R * 0.33} ${60 - R * 0.94}A${R} ${R} 0 0 1 ${60 + R * 0.33} ${60 - R * 0.94}Z" fill="${v === maxD && v ? "#ff3d8b" : "#ff6fae"}" stroke="#5a2346" stroke-width="2" transform="rotate(${i * 45} 60 60)"/>`;
  });
  rose += `<text x="60" y="13" font-size="11" font-weight="800" text-anchor="middle" fill="#5a2346">U</text>`;
  body.innerHTML = `<h2>Statistik 📊</h2>
    <div class="kpis">${kpi.map((x, i) => `<div class="kpi ol" style="background:${x[2]}"><b data-n="${x[0]}" data-d="${i === 3 ? 1 : 0}">0</b><span>${x[1]}</span></div>`).join("")}</div>
    <div class="card ol" style="margin-top:14px"><h3 style="margin:0">Foto per bulan</h3><div class="bars">${months.map((m) => `<div><span>${m[1]}</span><i data-h="${(m[1] / maxM) * 78 + 6}"></i>${esc(m[0])}</div>`).join("")}</div></div>
    <div class="card ol"><h3 style="margin:0 0 4px">Tag terfavorit</h3>${tags.length ? tags.map((t) => `<div class="tagbar"><span>#${esc(t[0])}</span><em data-w="${(t[1] / tags[0][1]) * 100}"></em><span>${t[1]}</span></div>`).join("") : '<p class="muted" style="margin:0">Belum ada tag. Tambahkan tag di editor entri.</p>'}</div>
    <div class="card ol" style="display:flex;gap:12px;align-items:center"><svg viewBox="0 0 120 120" width="116" height="116" style="flex:none">${rose}</svg><div><h3 style="margin:0">Arah favorit</h3><div style="font-size:14px">${maxD ? `Kamu paling sering motret menghadap <b>${DIRS[dirs.indexOf(maxD)]}</b> 🧭` : "Arah kamera tercatat dari foto berkompas (aplikasi Android) 🧭"}</div></div></div>`;
  body.querySelectorAll(".kpi b").forEach((b) => {
    const n = +b.dataset.n, dec = b.dataset.d === "1", t0 = performance.now();
    const f = (t) => {
      const p = Math.min(1, (t - t0) / 1000), v = n * (1 - (1 - p) ** 3);
      b.textContent = dec ? v.toLocaleString("id-ID", { maximumFractionDigits: 1 }) : Math.round(v).toLocaleString("id-ID");
      if (p < 1) requestAnimationFrame(f);
    };
    requestAnimationFrame(f);
  });
  setTimeout(() => {
    body.querySelectorAll(".bars i").forEach((el) => (el.style.height = el.dataset.h + "%"));
    body.querySelectorAll(".tagbar em").forEach((el) => (el.style.width = el.dataset.w + "%"));
  }, 60);
}

/** Sensor yang tersedia di HP/browser ini (deteksi fitur). */
function sensorHtml() {
  const s = [
    ["📍 GPS", "geolocation" in navigator],
    ["📷 Kamera", !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia)],
    ["🧭 Kompas", "DeviceOrientationEvent" in window],
    ["📳 Akselerometer", "DeviceMotionEvent" in window],
    ["💡 Cahaya", "AmbientLightSensor" in window],
  ];
  return `<div class="card ol"><h3 style="margin:0 0 6px">Sensor HP ini</h3>${s.map((x) => `<div class="set">${x[0]}<span class="tg ${x[1] ? "m" : "no"}">${x[1] ? "Ada ✓" : "Tidak ada"}</span></div>`).join("")}
    <p class="muted" style="margin:6px 0 0;font-size:12px">Step counter & sensor cahaya hanya bisa dibaca di aplikasi Android.</p></div>`;
}
async function startTrip() {
  // Hanya satu trip aktif: trip yang sedang berjalan diakhiri dulu (dengan konfirmasi)
  const at = activeTrip();
  if (at && !(await confirmBox("Ada trip yang masih aktif", `"${at.title}" akan diakhiri supaya foto baru masuk ke trip yang baru.`, "Akhiri & lanjut"))) return;
  const title = await promptBox("Mulai trip baru", "", "Mulai 🚀", "mis. Jelajah Kota Lama");
  if (!title) return;
  if (at) await saveTrip({ ...at, endTime: Date.now() });
  const id = await saveTrip({ title, startTime: Date.now(), endTime: null, coverId: null });
  await reload();
  confetti();
  toast("Trip dimulai! Tambahkan foto, lokasinya diatur per foto 📍");
  openTrip(id);
}

let followRoads = true;
async function openTrip(id) {
  const t = tripById(id);
  if (!t) return;
  const list = tripEntries(id);
  const located = list.filter(hasLoc);
  const cover = tripCover(t);
  const coverUrl = cover ? await photoUrl(cover.id) : "";
  const days = [];
  list.forEach((e) => {
    const key = new Date(e.takenAt).toDateString();
    const d = days.find((x) => x.key === key);
    if (d) d.items.push(e);
    else days.push({ key, t: e.takenAt, items: [e] });
  });
  const el = pushLayer(t.title, `
    <div class="photo" style="height:200px">${coverUrl ? `<img src="${coverUrl}" alt="">` : '<div style="height:100%;background:linear-gradient(135deg,#ffc2dc,#eadcff)"></div>'}</div>
    <p class="muted" style="margin:10px 0 0">${t.endTime ? "" : '<span class="act">● AKTIF</span> '}${esc(fmtRange(t.startTime, t.endTime))}</p>
    <div class="pills"><span>📷 ${list.length} foto</span><span id="tdKm">📏 ${kmText(pathM(located))}</span><span>📍 ${located.length} titik</span></div>
    <button class="btn full" id="tdAdd" style="margin-bottom:10px">📷 Tambah foto ke trip ini</button>
    <div class="row" style="margin-bottom:14px"><button class="btn" id="tdShare">📤 Bagikan</button><button class="btn y" id="tdRename">✏️ Ganti nama</button></div>
    ${located.length ? `<div class="tmap" id="tdMap"></div>
      ${located.length > 1 ? `<div class="switch"><div>🛣️ Ikuti jalan (online)<small id="tdNote">Rute dihitung server OSRM. Matikan untuk garis lurus.</small></div><button class="sw ${followRoads ? "on" : ""}" id="tdFollow" aria-label="Ikuti jalan"></button></div>` : ""}`
      : t.endTime ? '<p class="muted">Belum ada foto berlokasi di trip ini.</p>'
      : '<div class="tmap" id="tdMap"></div><p class="muted" id="tdHere">📡 Mencari posisimu…</p>'}
    <h3>Timeline</h3>
    ${days.length ? days.map((d) => `<div class="day">📅 ${esc(fmtDay(d.t))}</div>` + d.items.map((e) => {
      const n = located.indexOf(e);
      return `<button class="tl" data-id="${e.id}">${n >= 0 ? `<span class="num" style="background:${pinColor(n, located.length)}">${n + 1}</span>` : ""}<img src="${thumbUrl(e.id)}" alt=""><span><b>${esc(e.title || e.place || "Momen tanpa judul")} ${moodEmoji(e.mood)}</b><small>${esc(new Date(e.takenAt).toLocaleTimeString("id-ID", { hour: "2-digit", minute: "2-digit" }))}${e.place ? " · " + esc(e.place) : ""}</small></span></button>`;
    }).join("")).join("") : '<p class="muted">Belum ada foto. Tekan <b>📷 Tambah foto ke trip ini</b> di atas, lalu atur lokasinya lewat <b>🗺️ Pilih</b> (bisa cari "ITS").</p>'}
    <div class="row" style="margin-top:18px">${t.endTime ? "" : '<button class="btn l" id="tdEnd">🏁 Akhiri trip</button>'}<button class="btn danger" id="tdDel">🗑️ Hapus trip</button></div>`);
  const q = (s) => el.querySelector(s);
  el.querySelectorAll(".tl").forEach((b) => (b.onclick = () => openDetail(b.dataset.id)));
  q("#tdShare").onclick = () => openShare({ type: "trip", id });
  q("#tdAdd").onclick = () => {
    // setelah foto disimpan, halaman trip dibuka ulang supaya timeline & rute ikut terbarui
    refreshTop = () => { refreshTop = () => {}; popLayer(); setTimeout(() => openTrip(id), 380); };
    pickPhoto(id);
  };
  q("#tdRename").onclick = async () => {
    const title = await promptBox("Ganti nama trip", t.title, "Simpan");
    if (!title) return;
    await saveTrip({ ...t, title });
    await reload();
    popLayer();
    setTimeout(() => openTrip(id), 380);
  };
  if (q("#tdEnd")) q("#tdEnd").onclick = async () => {
    if (!(await confirmBox("Akhiri trip?", "Foto baru tidak akan otomatis masuk ke trip ini lagi.", "Akhiri"))) return;
    await saveTrip({ ...t, endTime: Date.now() });
    await reload();
    popLayer();
    toast("Trip selesai 🏁 Saatnya bagikan poster rutenya!");
  };
  q("#tdDel").onclick = async () => {
    if (!(await confirmBox("Hapus trip?", "Trip dihapus, tapi foto-fotonya tetap ada di peta.", "Hapus", true))) return;
    await removeTrip(id);
    await reload();
    popLayer();
    toast("Trip dihapus");
  };
  if (located.length) afterOpen(() => {
    const m = L.map(q("#tdMap"), { zoomControl: false }).setView([located[0].lat, located[0].lng], 15);
    L.tileLayer(TILE_URL, { maxZoom: 19, attribution: ATTRIBUTION, crossOrigin: true }).addTo(m);
    const routeLayer = L.layerGroup().addTo(m);
    drawRoute(m, routeLayer, located, followRoads, q("#tdNote"), (meters) => { q("#tdKm").textContent = "📏 " + kmText(meters); });
    if (q("#tdFollow")) q("#tdFollow").onclick = (ev) => {
      followRoads = !followRoads;
      ev.currentTarget.classList.toggle("on", followRoads);
      drawRoute(m, routeLayer, located, followRoads, q("#tdNote"), (meters) => { q("#tdKm").textContent = "📏 " + kmText(meters); });
    };
  });
  // Trip aktif tanpa foto berlokasi: tampilkan titik posisi sekarang agar peta tidak kosong
  else if (q("#tdHere")) afterOpen(async () => {
    const m = L.map(q("#tdMap"), { zoomControl: false }).setView(SURABAYA, 13);
    L.tileLayer(TILE_URL, { maxZoom: 19, attribution: ATTRIBUTION, crossOrigin: true }).addTo(m);
    try {
      const p = await currentPosition();
      L.marker([p.lat, p.lng], { icon: L.divIcon({ className: "", html: '<div class="udot"></div>', iconSize: [18, 18], iconAnchor: [9, 9] }) }).addTo(m);
      m.setView([p.lat, p.lng], 17);
      q("#tdHere").textContent = "📍 Kamu di sini. Titik foto akan muncul setelah kamu menambah foto.";
    } catch (e) {
      q("#tdHere").textContent = e && e.code === 1
        ? "Izin lokasi ditolak. Aktifkan lokasi untuk Safari/Chrome agar posisimu tampil."
        : "Belum ada foto berlokasi di trip ini.";
    }
  });
}

/** Rute gaya Google Maps (garis biru bertepi gelap + pin bernomor) di peta Leaflet. */
async function drawRoute(m, layer, located, follow, noteEl, onDistance) {
  const stops = located.map((e) => ({ lat: e.lat, lng: e.lng }));
  const paint = (path) => {
    layer.clearLayers();
    if (path.length > 1) {
      L.polyline(path.map((p) => [p.lat, p.lng]), { color: ROUTE_EDGE, weight: 9, opacity: 1, lineCap: "round", lineJoin: "round" }).addTo(layer);
      L.polyline(path.map((p) => [p.lat, p.lng]), { color: ROUTE_BLUE, weight: 6, opacity: 1, lineCap: "round", lineJoin: "round" }).addTo(layer);
    }
    stops.forEach((s, i) => L.marker([s.lat, s.lng], { icon: numberIcon(i + 1, pinColor(i, stops.length)) }).addTo(layer));
    if (onDistance) onDistance(pathM(path));
  };
  paint(stops);
  if (stops.length > 1) m.fitBounds(stops.map((s) => [s.lat, s.lng]), { padding: [40, 40], maxZoom: 16 });
  else m.setView([stops[0].lat, stops[0].lng], 16);
  if (!follow || stops.length < 2) {
    if (noteEl) noteEl.textContent = "Garis lurus antar titik foto.";
    return stops;
  }
  if (noteEl) noteEl.textContent = "Menghitung rute jalan…";
  const road = await roadRoute(stops);
  if (road) {
    paint(road);
    if (noteEl) noteEl.textContent = "Rute mengikuti jalan (OSRM).";
    return road;
  }
  if (noteEl) noteEl.textContent = "Rute jalan tidak tersedia (offline?), dipakai garis lurus.";
  return stops;
}

// ---------- bagikan ----------
/** Layar Bagikan: pilih bentuk → (atur peta) → pratinjau → share sheet / simpan. */
function openShare(ctx) {
  const isTrip = ctx.type === "trip";
  const trip = isTrip ? tripById(ctx.id) : null;
  const entry = isTrip ? null : entries.find((e) => e.id === ctx.id);
  const list = isTrip ? tripEntries(ctx.id) : [entry];
  const located = list.filter(hasLoc);
  const title = isTrip ? trip.title : entry.title || entry.place || "Momen tanpa judul";
  const cover = isTrip ? tripCover(trip) : entry;
  let route = located.map((e) => ({ lat: e.lat, lng: e.lng }));
  let shareFile = null;
  let shareMap = null;

  const el = pushLayer("Bagikan Jurnal", '<div id="sb"></div>', { onClose: () => shareMap && shareMap.remove() });
  const sb = el.querySelector("#sb");

  const options = () => {
    if (shareMap) { shareMap.remove(); shareMap = null; }
    if (isTrip && !list.length) {
      sb.innerHTML = `<div class="empty-share"><div style="font-size:54px">📭</div>
        <h3>Trip "${esc(title)}" belum punya foto</h3>
        <p class="muted">Poster dibuat dari foto di dalam trip. Tambahkan foto dulu, lalu atur lokasinya lewat <b>🗺️ Pilih</b> di editor (misalnya cari "ITS").</p>
        <button class="btn full" id="esAdd">📷 Tambah foto ke trip ini</button></div>`;
      sb.querySelector("#esAdd").onclick = () => {
        popLayer(); // kembali ke halaman trip
        refreshTop = () => { refreshTop = () => {}; popLayer(); setTimeout(() => openTrip(trip.id), 380); };
        pickPhoto(trip.id);
      };
      return;
    }
    sb.innerHTML = `<p class="muted" style="margin-top:0">Pilih bentuk kartu untuk "${esc(title)}", lalu kirim ke medsos atau simpan di HP.</p>
      <button class="opt ol" data-o="pola" ${cover ? "" : "disabled"}><span class="ill"><span style="background:#fff;border:2px solid #eee;padding:4px 4px 14px;transform:rotate(-7deg);display:block">${cover ? `<img src="${thumbUrl(cover.id)}" style="width:50px;height:50px;object-fit:cover;display:block" alt="">` : ""}</span></span><span><b>Kartu Polaroid</b><small>Foto dalam bingkai polaroid lengkap dengan judul, lokasi, dan tanggal.</small></span><span class="chev">›</span></button>
      <button class="opt ol" data-o="map" ${located.length ? "" : "disabled"}><span class="ill" style="background:#f2efe9">${miniRouteSvg(located.length)}</span><span><b>${isTrip ? "Poster Rute" : "Poster Lokasi"}</b><small>${located.length ? (isTrip ? "Rute ala Google Maps: pin bernomor, foto tiap tempat, dan statistik." : "Foto besar plus peta titik lokasi, pas untuk story.") : "Butuh minimal satu foto yang punya lokasi."}</small></span><span class="chev">›</span></button>
      ${isTrip ? "" : '<button class="opt ol" data-o="orig"><span class="ill" style="font-size:40px">🖼️</span><span><b>Foto Asli</b><small>Kirim file fotonya tanpa bingkai.</small></span><span class="chev">›</span></button>'}`;
    sb.querySelectorAll(".opt").forEach((b) => (b.onclick = () => {
      if (b.dataset.o === "pola") makePolaroid();
      else if (b.dataset.o === "map") mapSetup();
      else shareOriginal();
    }));
  };

  const busy = (msg) => {
    sb.innerHTML = `<div style="text-align:center;padding:60px 0"><svg viewBox="0 0 74 84" width="80" height="90" style="animation:bob 1s infinite"><use href="#snappy"/></svg><p style="font:800 16px 'Baloo 2'">${esc(msg)}</p></div>`;
  };

  const makePolaroid = async () => {
    busy("Menyiapkan polaroid…");
    try {
      const img = await loadImage(await photoBlob(cover.id));
      const c = await polaroid({
        photo: img,
        title,
        place: isTrip ? `${list.length} foto perjalanan` : entry.place || (hasLoc(entry) ? coordText(entry) : null),
        meta: isTrip ? fmtRange(trip.startTime, trip.endTime) : [fmtFull(entry.takenAt), entry.azimuth != null ? "🧭 " + dirName(entry.azimuth) : "", moodEmoji(entry.mood)].filter(Boolean).join("  ·  "),
      });
      await preview(c, "pola");
    } catch (_) {
      toast("Gagal membuat gambar 😢");
      options();
    }
  };

  const mapSetup = () => {
    const ratio = isTrip ? "960/860" : "960/580";
    sb.innerHTML = `<p class="muted" style="margin-top:0">Geser dan zoom peta sampai pas, lalu buat poster.</p>
      <div class="smap" style="aspect-ratio:${ratio};position:relative"><div id="smMap" style="position:absolute;inset:0"></div></div>
      ${isTrip && located.length > 1 ? `<div class="switch"><div>🛣️ Ikuti jalan (online)<small id="smNote"></small></div><button class="sw ${followRoads ? "on" : ""}" id="smFollow" aria-label="Ikuti jalan"></button></div>` : ""}
      <button class="btn full" id="smMake" style="margin-top:12px">🗺️ Buat poster</button>`;
    setTimeout(() => {
      shareMap = L.map(sb.querySelector("#smMap"), { zoomControl: false, zoomSnap: 0.25 });
      L.tileLayer(TILE_URL, { maxZoom: 19, attribution: ATTRIBUTION, crossOrigin: true }).addTo(shareMap);
      const layer = L.layerGroup().addTo(shareMap);
      const draw = async () => { route = await drawRoute(shareMap, layer, located, isTrip && followRoads, sb.querySelector("#smNote")); };
      draw();
      const f = sb.querySelector("#smFollow");
      if (f) f.onclick = () => { followRoads = !followRoads; f.classList.toggle("on", followRoads); draw(); };
    }, 30);
    sb.querySelector("#smMake").onclick = makeMapPoster;
  };

  const makeMapPoster = async () => {
    if (!shareMap) return;
    const box = sb.querySelector("#smMap");
    const w = 960;
    const h = isTrip ? 860 : 580;
    // Zoom poster = zoom tampilan + selisih skala lebar (peta HP ±350px → poster 960px)
    const zoom = shareMap.getZoom() + Math.log2(w / box.clientWidth);
    const center = shareMap.getCenter();
    busy("Menggambar peta & poster…");
    try {
      const mapCanvas = await renderMap({ center: { lat: center.lat, lng: center.lng }, zoom, w, h, route: isTrip ? route : [], stops: located.map((e) => ({ lat: e.lat, lng: e.lng })), pinScale: 1.6 });
      shareMap.remove();
      shareMap = null;
      let c;
      if (isTrip) {
        const thumbs = await Promise.all(located.slice(0, 4).map(async (e) => { const b = await db.get("blobs", "thumb-" + e.id); return b ? loadImage(b) : null; }));
        c = await routePoster({
          title,
          dateText: fmtRange(trip.startTime, trip.endTime),
          stats: [`📷 ${list.length} foto`, `📏 ${kmText(pathM(route))}`, `📍 ${located.length} titik`],
          map: mapCanvas,
          stops: located.map((e, i) => ({ title: e.title || e.place || "Momen tanpa judul", time: fmtFull(e.takenAt), thumb: thumbs[i] || null })),
        });
      } else {
        const img = await loadImage(await photoBlob(entry.id));
        c = await locationPoster({
          photo: img,
          title,
          place: entry.place || coordText(entry),
          meta: [fmtFull(entry.takenAt), entry.azimuth != null ? "🧭 " + dirName(entry.azimuth) : "", moodEmoji(entry.mood)].filter(Boolean).join("  ·  "),
          map: mapCanvas,
        });
      }
      await preview(c, "map");
    } catch (_) {
      toast("Gagal menggambar poster. Cek koneksi internet ya 🙏");
      options();
    }
  };

  const preview = async (canvas, kind) => {
    const blob = await new Promise((r) => canvas.toBlob(r, "image/png"));
    shareFile = new File([blob], `snapmap-${Date.now()}.png`, { type: "image/png" });
    const url = URL.createObjectURL(blob);
    const canShare = !!(navigator.canShare && navigator.canShare({ files: [shareFile] }));
    sb.innerHTML = `<img class="preview" src="${url}" alt="Pratinjau ${esc(title)}">
      <div class="row"><button class="btn" id="pvShare">📤 Bagikan</button><button class="btn y" id="pvSave">📥 Simpan ke HP</button></div>
      <p class="muted" style="text-align:center">${canShare ? "Di iPhone: Bagikan → pilih Instagram/WhatsApp, atau <b>Simpan Gambar</b> untuk masuk ke Foto." : "Browser ini belum mendukung menu share, gambar akan diunduh."}</p>
      <div class="row">${kind === "map" ? '<button class="btn w sm" id="pvMap">Atur ulang peta</button>' : ""}<button class="btn w sm" id="pvBack">Ganti bentuk</button></div>`;
    confetti();
    // navigator.share dipanggil langsung di handler klik (tanpa await sebelumnya) agar diizinkan Safari
    const doShare = () => {
      if (canShare) {
        navigator.share({ files: [shareFile], title }).catch((e) => { if (e.name !== "AbortError") toast("Gagal membagikan 😢"); });
      } else download(url, shareFile.name);
    };
    sb.querySelector("#pvShare").onclick = doShare;
    sb.querySelector("#pvSave").onclick = () => {
      const ios = /iP(hone|ad|od)/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
      if (ios && canShare) { toast("Pilih \"Simpan Gambar\" di menu yang muncul 📥"); doShare(); }
      else { download(url, shareFile.name); toast("Gambar diunduh 📥"); }
    };
    sb.querySelector("#pvBack").onclick = options;
    if (sb.querySelector("#pvMap")) sb.querySelector("#pvMap").onclick = mapSetup;
  };

  const shareOriginal = async () => {
    const b = await photoBlob(entry.id);
    const file = new File([b], `snapmap-${entry.id}.jpg`, { type: "image/jpeg" });
    if (navigator.canShare && navigator.canShare({ files: [file] })) {
      navigator.share({ files: [file], title }).catch((e) => { if (e.name !== "AbortError") toast("Gagal membagikan 😢"); });
    } else download(URL.createObjectURL(b), file.name);
  };

  options();
}

function miniRouteSvg(n) {
  const pts = n > 1 ? [[14, 82], [34, 58], [38, 32], [64, 20]] : [[42, 50]];
  const d = pts.map((p, i) => (i ? "L" : "M") + p.join(" ")).join(" ");
  return `<svg viewBox="0 0 84 100" width="84" height="100"><rect width="84" height="100" fill="#e8f0e3"/><rect x="60" width="24" height="100" fill="#aadaff"/><path d="M0 34L84 30M26 0L34 100M0 74L84 80" stroke="#fff" stroke-width="6"/>
    ${pts.length > 1 ? `<path d="${d}" fill="none" stroke="${ROUTE_EDGE}" stroke-width="8" stroke-linecap="round" stroke-linejoin="round"/><path d="${d}" fill="none" stroke="${ROUTE_BLUE}" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>` : ""}
    ${pts.map((p, i) => `<circle cx="${p[0]}" cy="${p[1]}" r="7" fill="${pinColor(i, pts.length)}" stroke="#fff" stroke-width="2"/>`).join("")}</svg>`;
}

function download(url, name) {
  const a = document.createElement("a");
  a.href = url;
  a.download = name;
  document.body.append(a);
  a.click();
  a.remove();
}

// ---------- pengaturan ----------
async function renderSettings() {
  let storage = "";
  try {
    if (navigator.storage && navigator.storage.estimate) {
      const est = await navigator.storage.estimate();
      storage = `${(est.usage / 1048576).toFixed(1)} MB terpakai`;
    }
  } catch (_) {}
  const user = getUser();
  $("settingsBody").innerHTML = `<h2>Pengaturan ⚙️</h2>
    <div class="card ol" id="acct"></div>
    ${sensorHtml()}
    <div class="card ol"><h3 style="margin-top:0">📱 Pasang di iPhone</h3>
      <p class="muted" style="margin:0">Buka di <b>Safari</b> → tombol <b>Bagikan</b> (kotak panah ke atas) → <b>Tambah ke Layar Utama</b>. SnapMap akan terbuka seperti aplikasi, dan datamu lebih aman tersimpan.</p></div>
    <div class="card ol"><h3 style="margin-top:0">💾 Data</h3>
      <p class="muted" style="margin-top:0">${entries.length} foto · ${trips.length} trip${storage ? " · " + storage : ""}. ${user ? "Tersimpan di perangkat ini dan tersinkron ke akunmu." : "Hanya tersimpan di browser HP ini."}</p>
      <div class="row"><button class="btn l" id="stSample">✨ Isi data contoh</button><button class="btn danger" id="stWipe">🗑️ Hapus semua</button></div></div>
    <div class="card ol"><h3 style="margin-top:0">ℹ️ Tentang</h3>
      <p class="muted" style="margin:0">SnapMap Web, versi sementara dari aplikasi Android SnapMap (Final Project Pemrograman Mobile). Peta © OpenStreetMap contributors · rute OSRM · nama tempat Nominatim${syncConfigured ? " · sinkron Supabase" : ""}.</p></div>`;
  renderAccount();
  $("stSample").onclick = createSampleData;
  $("stWipe").onclick = wipeAll;
}

/** Kartu Akun & Sinkron: form masuk/daftar, atau status sinkron + tombol keluar. */
function renderAccount() {
  const box = $("acct");
  if (!box) return;
  const user = getUser();
  const st = getStatus();
  if (!syncConfigured) {
    box.innerHTML = `<h3 style="margin-top:0">☁️ Akun & Sinkron</h3><p class="muted" style="margin:0">Sinkron cloud belum diaktifkan di versi ini. Data tetap aman tersimpan di perangkat.</p>`;
    return;
  }
  if (!user) {
    box.innerHTML = `<h3 style="margin-top:0">☁️ Akun & Sinkron</h3>
      <p class="muted" style="margin-top:0">Masuk supaya foto & trip tersimpan di cloud dan bisa dibuka dari HP lain. Data yang sudah ada di HP ini ikut terunggah.</p>
      <form id="authForm" autocomplete="on">
        <input class="field" id="auEmail" type="email" inputmode="email" autocomplete="username" placeholder="Email" required>
        <input class="field" id="auPass" type="password" autocomplete="current-password" placeholder="Kata sandi (min. 6 karakter)" minlength="6" required>
        <div class="row"><button class="btn" type="submit" data-act="in">Masuk</button><button class="btn y" type="submit" data-act="up">Daftar</button></div>
      </form>
      ${st.error ? `<p style="color:#d6337f;font-weight:800;margin-bottom:0">${esc(st.error)}</p>` : ""}`;
    let act = "in";
    box.querySelectorAll("[data-act]").forEach((b) => (b.onclick = () => (act = b.dataset.act)));
    box.querySelector("#authForm").onsubmit = async (ev) => {
      ev.preventDefault();
      const email = box.querySelector("#auEmail").value.trim();
      const pass = box.querySelector("#auPass").value;
      box.querySelectorAll("button").forEach((b) => (b.disabled = true));
      try {
        if (act === "up") {
          const r = await signUp(email, pass);
          if (r.needsConfirm) {
            modal(`<h3 style="margin-top:0">Cek emailmu 📬</h3><p class="muted">Link konfirmasi sudah dikirim ke <b>${esc(email)}</b>. Buka link itu, lalu kembali ke sini dan tekan Masuk.</p><button class="btn full" id="okMail">Oke</button>`);
            $("okMail").onclick = closeModal;
          } else toast("Akun dibuat, selamat datang! 💕");
        } else {
          await signIn(email, pass);
          toast("Berhasil masuk! Menyinkronkan… ☁️");
        }
      } catch (err) {
        toast(err.message);
      } finally {
        box.querySelectorAll("button").forEach((b) => (b.disabled = false));
      }
    };
    return;
  }
  const label = {
    syncing: "🔄 Menyinkronkan…",
    ok: `✅ Tersinkron ${st.at ? new Date(st.at).toLocaleTimeString("id-ID", { hour: "2-digit", minute: "2-digit" }) : ""}`,
    offline: "📴 Offline. Perubahan disimpan dan dikirim saat online.",
    error: `⚠️ ${st.error || "Sinkron gagal"}`,
    idle: "☁️ Siap sinkron",
  }[st.state] || "☁️ Siap sinkron";
  box.innerHTML = `<h3 style="margin-top:0">☁️ Akun & Sinkron</h3>
    <p style="margin:0 0 4px;font-weight:800">${esc(user.email || "")}</p>
    <p class="muted" style="margin-top:0">${esc(label)}</p>
    <div class="row"><button class="btn" id="syNow" ${st.state === "syncing" ? "disabled" : ""}>🔄 Sinkron sekarang</button><button class="btn w" id="syOut">Keluar</button></div>`;
  $("syNow").onclick = () => syncNow().catch(() => {});
  $("syOut").onclick = async () => {
    if (!(await confirmBox("Keluar dari akun?", "Data di HP ini dihapus setelah semua perubahan terkirim. Datamu tetap aman di cloud dan muncul lagi saat masuk.", "Keluar"))) return;
    try {
      await signOut();
      urls.forEach((u) => u && URL.revokeObjectURL(u));
      urls.clear();
      await reload();
      toast("Sudah keluar 👋");
    } catch (err) {
      toast(err.message);
    }
  };
}

async function wipeAll() {
  const cloud = !!getUser();
  const m = modal(`<h3 style="margin-top:0">Hapus semua data?</h3><p class="muted">Semua foto, entri, dan trip ${cloud ? "di perangkat ini <b>dan di akun cloud-mu</b>" : "di perangkat ini"} akan hilang permanen. Ketik <b>HAPUS</b> untuk lanjut.</p><input class="field" id="wipeIn" autocomplete="off"><div class="row"><button class="btn w" data-r="0">Batal</button><button class="btn danger" data-r="1" disabled>Hapus</button></div>`);
  const input = m.querySelector("#wipeIn");
  const ok = m.querySelector('[data-r="1"]');
  input.oninput = () => (ok.disabled = input.value.trim().toUpperCase() !== "HAPUS");
  m.querySelector('[data-r="0"]').onclick = closeModal;
  ok.onclick = async () => {
    closeModal();
    if (cloud) {
      // Tandai semua terhapus agar ikut terhapus di cloud saat sinkron
      for (const e of entries) await removeEntry(e.id);
      for (const t of trips) await removeTrip(t.id);
    } else {
      await Promise.all([db.clear("entries"), db.clear("trips"), db.clear("blobs")]);
    }
    urls.forEach((u) => u && URL.revokeObjectURL(u));
    urls.clear();
    await reload();
    toast("Semua data dihapus");
  };
}

async function createSampleData() {
  toast("Membuat data contoh… ✨");
  const day = 86400000;
  const now = Date.now();
  const tA = await saveTrip({ title: "Jelajah Kota Lama", startTime: now - 2 * 3600000 - day * 0, endTime: null, coverId: null });
  const tB = await saveTrip({ title: "Akhir Pekan Timur", startTime: now - 8 * day, endTime: now - 7 * day + 9 * 3600000, coverId: null });
  const S = [
    { trip: tA, t: now - 110 * 60000, title: "Cerita di House of Sampoerna", place: "House of Sampoerna", lat: -7.23099, lng: 112.73426, az: 80, mood: "kagum", tags: ["museum", "bangunan"], c: ["#ffd6f0", "#ff9ccc"], e: "🏠" },
    { trip: tA, t: now - 70 * 60000, title: "Sore di Tugu Pahlawan", place: "Tugu Pahlawan", lat: -7.24585, lng: 112.73782, az: 0, mood: "tenang", tags: ["monumen", "langit"], c: ["#e6d9ff", "#b98cff"], e: "🏛️" },
    { trip: tA, t: now - 20 * 60000, title: "Lampu Jalan Tunjungan", place: "Jalan Tunjungan", lat: -7.26004, lng: 112.73985, az: 200, mood: "senang", tags: ["jalan", "malam"], c: ["#ffc2dc", "#ff6fae"], e: "🌃" },
    { trip: tB, t: now - 8 * day + 10 * 3600000, title: "Monumen Kapal Selam", place: "Monumen Kapal Selam", lat: -7.26553, lng: 112.75029, az: 300, mood: "kagum", tags: ["monumen", "kapal"], c: ["#d6f0ff", "#8ec5ff"], e: "🚢" },
    { trip: tB, t: now - 7 * day + 6 * 3600000, title: "Subuh di Al-Akbar", place: "Masjid Nasional Al-Akbar", lat: -7.33638, lng: 112.71518, az: 20, mood: "tenang", tags: ["masjid", "langit"], c: ["#fff0b3", "#ffc2dc"], e: "🕌" },
    { trip: tB, t: now - 7 * day + 9 * 3600000, title: "Senja di Suramadu", place: "Jembatan Suramadu", lat: -7.18935, lng: 112.77669, az: 60, mood: "senang", tags: ["jembatan", "laut"], c: ["#ffd6ea", "#b98cff"], e: "🌉" },
  ];
  for (const s of S) {
    const img = await sampleImage(s.c, s.e);
    const [photo, thumb] = await Promise.all([resize(img, 1600), resize(img, 320, 0.8, true)]);
    const id = newId();
    await savePhoto(id, photo, thumb); // foto dulu, baru entri (aman untuk sinkron)
    await saveEntry({ id, title: s.title, note: "", mood: s.mood, tags: s.tags, tripId: s.trip, takenAt: s.t, createdAt: now, lat: s.lat, lng: s.lng, place: s.place, azimuth: s.az });
  }
  await reload();
  confetti();
  toast("Data contoh siap! Cek peta & trip 💕");
  showTab("map");
  filter = "all";
  fitVisible();
}

// ---------- mulai ----------
(async () => {
  try {
    await migrateNumericIds();
    await reload();
    fitVisible();
    requestPersistence();
  } catch (_) {
    say("Penyimpanan browser tidak tersedia (mode privat?). Data tidak akan tersimpan 😢");
  }
  // Status sinkron → perbarui kartu akun; data dari cloud berubah → muat ulang tampilan
  onStatus(() => renderAccount());
  initSync(() => reload().catch(() => {})).catch(() => {});
  if ("serviceWorker" in navigator && location.protocol === "https:") {
    navigator.serviceWorker.register("sw.js").catch(() => {});
  }
})();
