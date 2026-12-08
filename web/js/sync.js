// Sinkron cloud dengan Supabase: login email + kata sandi, lalu
// tarik perubahan dari server (pull) → kirim perubahan lokal (push).
// Konflik: versi dengan updatedAt (waktu ubah) paling baru yang menang.
import { SUPABASE_URL, SUPABASE_ANON_KEY } from "./config.js";
import { db } from "./db.js";
import { setChangeListener, setGuestCheck } from "./store.js";

const SUPABASE_CDN = "https://cdn.jsdelivr.net/npm/@supabase/supabase-js@2.49.4/+esm";
const BUCKET = "photos";
const PAGE = 500;
const OWNER_KEY = "snapmap-owner";

export const syncConfigured = !!(SUPABASE_URL && SUPABASE_ANON_KEY);

let sb = null;
let user = null;
let status = { state: syncConfigured ? "idle" : "off", at: null, error: null };
const listeners = new Set();
let timer = null;
let running = false;
let again = false;
let onDataChanged = () => {};

export const getUser = () => user;
export const getStatus = () => status;
export function onStatus(fn) {
  listeners.add(fn);
}
function emit(patch) {
  status = { ...status, ...patch };
  listeners.forEach((fn) => fn(status, user));
}

/** Pesan galat yang ramah untuk pengguna. */
function friendly(err) {
  const m = String((err && (err.message || err.error_description)) || err || "");
  if (/invalid login credentials/i.test(m)) return "Email atau kata sandi salah.";
  if (/email not confirmed/i.test(m)) return "Email belum dikonfirmasi. Cek kotak masuk emailmu.";
  if (/already registered|already exists/i.test(m)) return "Email ini sudah terdaftar. Silakan masuk.";
  if (/password should be at least/i.test(m)) return "Kata sandi minimal 6 karakter.";
  if (/failed to fetch|network/i.test(m)) return "Tidak ada koneksi internet.";
  if (/row-level security|permission/i.test(m)) return "Akses ditolak database. Pastikan schema.sql sudah dijalankan.";
  if (/bucket not found/i.test(m)) return "Penyimpanan foto belum dibuat. Jalankan schema.sql.";
  return m || "Terjadi kesalahan.";
}

export async function initSync(dataChanged) {
  onDataChanged = dataChanged;
  setGuestCheck(() => !user);
  setChangeListener(() => schedule());
  if (!syncConfigured) return;
  try {
    const { createClient } = await import(SUPABASE_CDN);
    sb = createClient(SUPABASE_URL, SUPABASE_ANON_KEY, {
      auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true },
    });
  } catch (_) {
    emit({ state: "error", error: "Modul sinkron gagal dimuat (offline?). Coba buka ulang saat online." });
    return;
  }
  const { data } = await sb.auth.getSession();
  await setUser(data.session ? data.session.user : null);
  sb.auth.onAuthStateChange((_event, session) => {
    const u = session ? session.user : null;
    if ((u && u.id) !== (user && user.id)) setUser(u);
  });
  window.addEventListener("online", () => schedule(500));
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") schedule(800);
  });
}

async function clearLocal() {
  await Promise.all([db.clear("entries"), db.clear("trips"), db.clear("blobs")]);
}

async function setUser(u) {
  if (u) {
    const owner = localStorage.getItem(OWNER_KEY);
    // Perangkat dipakai akun lain sebelumnya → kosongkan dulu agar data tidak tercampur
    if (owner && owner !== u.id) {
      await clearLocal();
      onDataChanged();
    }
    localStorage.setItem(OWNER_KEY, u.id);
  }
  user = u;
  emit({ state: u ? "idle" : "idle", error: null });
  if (u) schedule(0);
}

export async function signUp(email, password) {
  if (!sb) throw new Error("Sinkron belum aktif");
  const { data, error } = await sb.auth.signUp({
    email,
    password,
    options: { emailRedirectTo: location.origin + location.pathname },
  });
  if (error) throw new Error(friendly(error));
  return { needsConfirm: !data.session };
}

export async function signIn(email, password) {
  if (!sb) throw new Error("Sinkron belum aktif");
  const { error } = await sb.auth.signInWithPassword({ email, password });
  if (error) throw new Error(friendly(error));
}

/** Keluar: kirim perubahan yang tersisa, lalu hapus salinan lokal (data aman di cloud). */
export async function signOut() {
  if (!sb) return;
  try {
    await syncNow();
  } catch (_) {}
  const pending = (await db.all("entries")).some((e) => e.dirty) || (await db.all("trips")).some((t) => t.dirty);
  if (pending) throw new Error("Masih ada data yang belum terkirim. Sambungkan internet lalu coba lagi.");
  const uid = user && user.id;
  await sb.auth.signOut();
  user = null;
  await clearLocal();
  localStorage.removeItem(OWNER_KEY);
  if (uid) ["trips", "entries"].forEach((t) => localStorage.removeItem(cursorKey(uid, t)));
  emit({ state: "idle", at: null, error: null });
  onDataChanged();
}

export function schedule(delay = 1500) {
  if (!sb || !user) return;
  clearTimeout(timer);
  timer = setTimeout(() => syncNow().catch(() => {}), delay);
}

export async function syncNow() {
  if (!sb || !user) return;
  if (running) {
    again = true;
    return;
  }
  if (!navigator.onLine) {
    emit({ state: "offline", error: null });
    return;
  }
  running = true;
  emit({ state: "syncing", error: null });
  try {
    const changed = await pull();
    await push();
    emit({ state: "ok", at: Date.now(), error: null });
    if (changed) onDataChanged();
  } catch (err) {
    emit({ state: "error", error: friendly(err) });
    throw err;
  } finally {
    running = false;
    if (again) {
      again = false;
      schedule(300);
    }
  }
}

// ---------- konversi lokal ↔ baris database ----------
const tripRow = (t) => ({
  id: t.id,
  title: t.title,
  start_time: t.startTime,
  end_time: t.endTime ?? null,
  cover_id: t.coverId ?? null,
  updated_at: t.updatedAt,
  deleted: !!t.deleted,
});
const entryRow = (e) => ({
  id: e.id,
  trip_id: e.tripId ?? null,
  title: e.title || null,
  note: e.note || null,
  mood: e.mood || null,
  tags: e.tags || [],
  lat: e.lat ?? null,
  lng: e.lng ?? null,
  place: e.place ?? null,
  azimuth: e.azimuth ?? null,
  taken_at: e.takenAt,
  created_at: e.createdAt ?? null,
  updated_at: e.updatedAt,
  deleted: !!e.deleted,
});
const fromTrip = (r) => ({ id: r.id, title: r.title, startTime: r.start_time, endTime: r.end_time, coverId: r.cover_id, updatedAt: r.updated_at });
const fromEntry = (r) => ({
  id: r.id,
  tripId: r.trip_id,
  title: r.title || "",
  note: r.note || "",
  mood: r.mood,
  tags: r.tags || [],
  lat: r.lat,
  lng: r.lng,
  place: r.place,
  azimuth: r.azimuth,
  takenAt: r.taken_at,
  createdAt: r.created_at,
  updatedAt: r.updated_at,
});

const cursorKey = (uid, table) => `snapmap-cursor-${uid}-${table}`;
const photoPath = (id, thumb) => `${user.id}/${id}${thumb ? "_t" : ""}.jpg`;

// ---------- pull ----------
async function pull() {
  let changed = false;
  for (const table of ["trips", "entries"]) {
    const key = cursorKey(user.id, table);
    let cursor = localStorage.getItem(key) || "1970-01-01T00:00:00Z";
    for (;;) {
      // gte (bukan gt) supaya baris dengan waktu server sama di batas halaman tidak terlewat
      const { data, error } = await sb.from(table).select("*").gte("server_updated_at", cursor).order("server_updated_at", { ascending: true }).limit(PAGE);
      if (error) throw error;
      for (const row of data) changed = (await mergeRow(table, row)) || changed;
      if (data.length) {
        cursor = data[data.length - 1].server_updated_at;
        localStorage.setItem(key, cursor);
      }
      if (data.length < PAGE) break;
    }
  }
  return changed;
}

async function mergeRow(table, row) {
  const local = await db.get(table, row.id);
  if (local && local.updatedAt > row.updated_at) return false; // versi lokal lebih baru → dikirim saat push
  if (local && local.updatedAt === row.updated_at) {
    if (local.dirty) await db.put(table, { ...local, dirty: false, photoSynced: true });
    return false;
  }
  if (row.deleted) {
    if (!local) return false;
    await db.del(table, row.id);
    if (table === "entries") {
      await db.del("blobs", "photo-" + row.id);
      await db.del("blobs", "thumb-" + row.id);
    }
    return true;
  }
  const rec = table === "trips" ? fromTrip(row) : fromEntry(row);
  await db.put(table, { ...rec, dirty: false, photoSynced: true });
  if (table === "entries" && !(await db.get("blobs", "thumb-" + row.id))) {
    try {
      const { data } = await sb.storage.from(BUCKET).download(photoPath(row.id, true));
      if (data) await db.put("blobs", data, "thumb-" + row.id);
    } catch (_) {}
  }
  return true;
}

// ---------- push ----------
async function markClean(table, sent) {
  const cur = await db.get(table, sent.id);
  if (!cur) return;
  if (cur.updatedAt !== sent.updatedAt) {
    // Diubah lagi selama sinkron: tetap dirty, tapi catat foto sudah terunggah
    if (sent.photoSynced && !cur.photoSynced) await db.put(table, { ...cur, photoSynced: true });
    return;
  }
  if (sent.deleted) await db.del(table, sent.id);
  else await db.put(table, { ...cur, dirty: false, photoSynced: sent.photoSynced ?? cur.photoSynced });
}

async function upsertChunks(table, rows) {
  for (let i = 0; i < rows.length; i += 200) {
    const { error } = await sb.from(table).upsert(rows.slice(i, i + 200));
    if (error) throw error;
  }
}

async function push() {
  const trips = (await db.all("trips")).filter((t) => t.dirty);
  if (trips.length) {
    await upsertChunks("trips", trips.map(tripRow));
    for (const t of trips) await markClean("trips", t);
  }

  const entries = (await db.all("entries")).filter((e) => e.dirty);
  for (const e of entries) {
    if (e.deleted) {
      await sb.storage.from(BUCKET).remove([photoPath(e.id, false), photoPath(e.id, true)]);
    } else if (!e.photoSynced) {
      // Foto diunggah dulu, baru barisnya, supaya perangkat lain tidak menemukan entri tanpa foto
      for (const thumb of [true, false]) {
        const blob = await db.get("blobs", (thumb ? "thumb-" : "photo-") + e.id);
        if (!blob) continue;
        const { error } = await sb.storage.from(BUCKET).upload(photoPath(e.id, thumb), blob, { upsert: true, contentType: "image/jpeg" });
        if (error) throw error;
      }
      e.photoSynced = true;
    }
  }
  if (entries.length) {
    await upsertChunks("entries", entries.map(entryRow));
    for (const e of entries) await markClean("entries", e);
  }
}

/** Foto ukuran penuh: dari perangkat, atau diunduh dari cloud saat pertama kali dibuka. */
export async function photoBlob(id) {
  const local = await db.get("blobs", "photo-" + id);
  if (local) return local;
  if (sb && user && navigator.onLine) {
    try {
      const { data } = await sb.storage.from(BUCKET).download(photoPath(id, false));
      if (data) {
        await db.put("blobs", data, "photo-" + id);
        return data;
      }
    } catch (_) {}
  }
  return db.get("blobs", "thumb-" + id);
}
