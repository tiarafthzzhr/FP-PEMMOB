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
  else if ($("say").textContent.startsWith("Haii! Memuat")) say(`Ada ${entries.length} momen di petamu. Ketuk pin fotonya ya! 💕`);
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
const TIPS = ["Ketuk chip di atas buat filter trip atau tag 🔍", "Mulai trip di tab Trip, foto baru otomatis masuk 🎒", "Bagikan trip jadi poster rute ala Google Maps 🗺️", "Pasang ke Layar Utama biar kayak aplikasi beneran 📱"];
let tipIdx = 0;
$("mascot").onclick = () => say(TIPS[tipIdx++ % TIPS.length]);

// ---------- tambah foto ----------
// Tujuan foto berikutnya: null = dari peta; berisi id trip = ditambahkan dari halaman trip
let pickTarget = null;
/** Buka pemilih foto iPhone (Ambil Foto / Galeri). Harus dipanggil langsung dari ketukan. */
function pickPhoto(tripId = null) {
  pickTarget = tripId;
  const input = $("filePick");
  input.value = "";
  input.click();
}
$("btnAdd").onclick = () => pickPhoto(null);
$("filePick").onchange = async (ev) => {
  const file = ev.target.files && ev.target.files[0];
  const tripId = pickTarget;
  pickTarget = null;
  if (file) openEditor({ file, tripId, stay: !!tripId });
  ev.target.value = "";
};

/**
 * Editor entri. Mode baru: { file, tripId?, stay? } → baca EXIF, kecilkan foto, cari lokasi.
 * stay = tetap di halaman trip setelah simpan. Mode edit: { id }.
 */
async function openEditor({ file, id, tripId, stay }) {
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
      [newPhoto, newThumb] = await Promise.all([resize(file, 1600, 0.85), resize(file, 320, 0.8, true)]);
      previewUrl = URL.createObjectURL(newPhoto);
      q("#edPhoto").innerHTML = `<img src="${previewUrl}" alt="">`;
      q("#edSave").disabled = false;
      if (exif.lat != null) await setLoc(exif.lat, exif.lng, "dari foto");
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
    ${at ? "" : '<button class="btn full" id="tpNew" style="margin-bottom:16px">＋ Mulai trip baru</button>'}
    ${trips.length ? trips.map((t) => {
      const list = tripEntries(t.id);
      const cover = tripCover(t);
      const km = pathM(list.filter(hasLoc));
      return `<button class="trip ol" data-id="${t.id}"><div class="cv">${cover ? `<img src="${thumbUrl(cover.id)}" alt="">` : ""}${t.endTime ? "" : '<span class="act">● AKTIF</span>'}</div>
        <div class="bd"><b>${esc(t.title)}</b><span class="muted">${esc(fmtRange(t.startTime, t.endTime))}</span>
        <div class="st"><span>📷 ${list.length} foto</span>${km > 0 ? `<span>📏 ${kmText(km)}</span>` : ""}</div></div></button>`;
    }).join("") : `<div class="empty card ol"><svg viewBox="0 0 74 84"><use href="#snappy"/></svg><h3>Belum ada trip</h3><p class="muted">Mulai trip, lalu setiap foto baru otomatis masuk ke trip itu.</p></div>`}`;
  if ($("tpNew")) $("tpNew").onclick = startTrip;
  body.querySelectorAll(".trip").forEach((b) => (b.onclick = () => openTrip(b.dataset.id)));
}
async function startTrip() {
  const title = await promptBox("Mulai trip baru", "", "Mulai 🚀", "mis. Jelajah Kota Lama");
  if (!title) return;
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
      ${located.length > 1 ? `<div class="switch"><div>🛣️ Ikuti jalan (online)<small id="tdNote">Rute dihitung server OSRM. Matikan untuk garis lurus.</small></div><button class="sw ${followRoads ? "on" : ""}" id="tdFollow" aria-label="Ikuti jalan"></button></div>` : ""}` : '<p class="muted">Belum ada foto berlokasi di trip ini.</p>'}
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
  $("settingsBody").innerHTML = `<h2>Atur ⚙️</h2>
    <div class="card ol" id="acct"></div>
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
