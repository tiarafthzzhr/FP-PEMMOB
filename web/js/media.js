// Foto: baca EXIF (tanggal, GPS, arah), kecilkan ukuran, dan buat thumbnail.

/** Baca metadata EXIF dari JPEG. Mengembalikan {takenAt?, lat?, lng?, azimuth?}. */
export async function readExif(file) {
  try {
    const buf = await file.slice(0, 256 * 1024).arrayBuffer();
    const v = new DataView(buf);
    if (v.byteLength < 4 || v.getUint16(0) !== 0xffd8) return {};
    let o = 2;
    while (o < v.byteLength - 10) {
      const marker = v.getUint16(o);
      const len = v.getUint16(o + 2);
      if (marker === 0xffe1 && v.getUint32(o + 4) === 0x45786966) return parseTiff(v, o + 10);
      if ((marker & 0xff00) !== 0xff00) break;
      o += 2 + len;
    }
  } catch (_) {}
  return {};
}

function parseTiff(v, s) {
  const le = v.getUint16(s) === 0x4949;
  const u16 = (p) => v.getUint16(p, le);
  const u32 = (p) => v.getUint32(p, le);
  const SIZES = { 1: 1, 2: 1, 3: 2, 4: 4, 5: 8, 7: 1, 9: 4, 10: 8 };
  const readIfd = (p) => {
    const n = u16(p);
    const r = {};
    for (let i = 0; i < n; i++) {
      const e = p + 2 + i * 12;
      r[u16(e)] = { type: u16(e + 2), count: u32(e + 4), off: e + 8 };
    }
    return r;
  };
  const valueOffset = (t) => (t.count * (SIZES[t.type] || 1) > 4 ? s + u32(t.off) : t.off);
  const rational = (p) => u32(p) / (u32(p + 4) || 1);
  const ascii = (t) => {
    const p = valueOffset(t);
    let r = "";
    for (let i = 0; i < t.count - 1; i++) r += String.fromCharCode(v.getUint8(p + i));
    return r;
  };
  const out = {};
  const ifd0 = readIfd(s + u32(s + 4));
  if (ifd0[0x8769]) {
    const exif = readIfd(s + u32(ifd0[0x8769].off));
    const d = exif[0x9003] || exif[0x9004];
    if (d) {
      const m = ascii(d).match(/(\d+):(\d+):(\d+) (\d+):(\d+):(\d+)/);
      if (m) out.takenAt = new Date(+m[1], m[2] - 1, +m[3], +m[4], +m[5], +m[6]).getTime();
    }
  }
  if (ifd0[0x8825]) {
    const g = readIfd(s + u32(ifd0[0x8825].off));
    const dms = (t) => {
      const p = valueOffset(t);
      return rational(p) + rational(p + 8) / 60 + rational(p + 16) / 3600;
    };
    if (g[2] && g[4]) {
      let lat = dms(g[2]);
      let lng = dms(g[4]);
      if (g[1] && String.fromCharCode(v.getUint8(g[1].off)) === "S") lat = -lat;
      if (g[3] && String.fromCharCode(v.getUint8(g[3].off)) === "W") lng = -lng;
      if (isFinite(lat) && isFinite(lng) && (lat !== 0 || lng !== 0)) {
        out.lat = lat;
        out.lng = lng;
      }
    }
    if (g[17]) out.azimuth = rational(valueOffset(g[17])); // GPSImgDirection
  }
  return out;
}

/** Muat File/Blob jadi <img> (browser modern otomatis memutar sesuai orientasi EXIF). */
export function loadImage(blob) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(blob);
    const img = new Image();
    img.onload = () => {
      URL.revokeObjectURL(url);
      resolve(img);
    };
    img.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("Gambar tidak bisa dibuka"));
    };
    img.src = url;
  });
}

/** Kecilkan gambar (sisi terpanjang maks. maxSide) dan kembalikan JPEG Blob. */
export async function resize(blob, maxSide, quality = 0.85, square = false) {
  const img = await loadImage(blob);
  let w = img.naturalWidth;
  let h = img.naturalHeight;
  let sx = 0, sy = 0, sw = w, sh = h;
  if (square) {
    const side = Math.min(w, h);
    sx = (w - side) / 2;
    sy = (h - side) / 2;
    sw = sh = side;
    w = h = Math.min(side, maxSide);
  } else {
    const k = Math.min(1, maxSide / Math.max(w, h));
    w = Math.round(w * k);
    h = Math.round(h * k);
  }
  const c = document.createElement("canvas");
  c.width = w;
  c.height = h;
  c.getContext("2d").drawImage(img, sx, sy, sw, sh, 0, 0, w, h);
  return new Promise((resolve) => c.toBlob(resolve, "image/jpeg", quality));
}

/** Lokasi GPS saat ini (perlu izin lokasi & HTTPS). */
function getPosition(opts) {
  return new Promise((resolve, reject) => {
    if (!navigator.geolocation) return reject(new Error("GPS tidak tersedia"));
    navigator.geolocation.getCurrentPosition(
      (p) => resolve({ lat: p.coords.latitude, lng: p.coords.longitude }),
      (e) => reject(e),
      opts
    );
  });
}

/**
 * Posisi sekarang. GPS akurat dulu; kalau lama/tidak dapat sinyal (mis. di dalam gedung
 * atau tepat setelah izin diberikan), coba sekali lagi dengan lokasi perkiraan (Wi-Fi/seluler).
 * Error code 1 = izin ditolak (tidak dicoba ulang).
 */
export async function currentPosition() {
  try {
    return await getPosition({ enableHighAccuracy: true, timeout: 12000, maximumAge: 30000 });
  } catch (e) {
    if (e && e.code === 1) throw e;
    return getPosition({ enableHighAccuracy: false, timeout: 10000, maximumAge: 120000 });
  }
}

/**
 * Cari tempat dari nama (OpenStreetMap Nominatim), diprioritaskan sekitar Surabaya.
 * Dipanggil hanya saat pengguna menekan Cari (bukan tiap ketikan) sesuai kebijakan Nominatim.
 */
export async function searchPlaces(query) {
  const q = encodeURIComponent(query.trim());
  if (!q) return [];
  const r = await fetch(
    `https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&accept-language=id&countrycodes=id&viewbox=112.55,-7.15,112.90,-7.42&q=${q}`
  );
  if (!r.ok) throw new Error("Pencarian gagal");
  const list = await r.json();
  return list.map((p) => ({
    lat: +p.lat,
    lng: +p.lon,
    name: p.name || p.display_name.split(",")[0],
    detail: p.display_name,
  }));
}

/**
 * Saran tempat sambil mengetik (Photon, berbasis OpenStreetMap; memang dibuat untuk
 * search-as-you-type, beda dengan Nominatim). Hasil diprioritaskan dekat `near`
 * dan dibatasi ke Indonesia. `signal` untuk membatalkan permintaan lama.
 */
export async function suggestPlaces(query, near, signal) {
  const q = encodeURIComponent(query.trim());
  if (!q) return [];
  const bias = near ? `&lat=${near.lat.toFixed(4)}&lon=${near.lng.toFixed(4)}` : "";
  const r = await fetch(`https://photon.komoot.io/api/?q=${q}&limit=8&lang=default${bias}`, { signal });
  if (!r.ok) throw new Error("Saran gagal");
  const j = await r.json();
  const seen = new Set();
  const out = [];
  for (const f of j.features || []) {
    const p = f.properties || {};
    if (p.countrycode && p.countrycode !== "ID") continue;
    const name = p.name || p.street;
    if (!name) continue;
    const detail = [p.name ? p.street : null, p.district, p.city || p.county, p.state]
      .filter((x, i, a) => x && x !== name && a.indexOf(x) === i).join(", ");
    const key = name + "|" + detail;
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({ lat: f.geometry.coordinates[1], lng: f.geometry.coordinates[0], name, detail: detail || "Indonesia" });
    if (out.length === 6) break;
  }
  return out;
}

/** Nama tempat dari koordinat (OpenStreetMap Nominatim). Null jika gagal/offline. */
export async function reverseGeocode(lat, lng) {
  try {
    const r = await fetch(
      `https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=17&accept-language=id&lat=${lat}&lon=${lng}`
    );
    if (!r.ok) return null;
    const j = await r.json();
    const a = j.address || {};
    return j.name || a.attraction || a.road || a.neighbourhood || a.suburb || a.city_district || a.city || null;
  } catch (_) {
    return null;
  }
}
