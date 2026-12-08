// Lapisan data offline-first: semua perubahan ditulis ke IndexedDB dulu (langsung tampil),
// ditandai "dirty", lalu dikirim ke Supabase oleh sync.js saat online & sudah login.
import { db } from "./db.js";

export const newId = () =>
  crypto.randomUUID ? crypto.randomUUID() : "id-" + Date.now().toString(36) + Math.random().toString(36).slice(2);

let onChange = () => {};
/** sync.js mendaftarkan callback agar sinkron dijadwalkan setiap ada perubahan lokal. */
export function setChangeListener(fn) {
  onChange = fn;
}
let guestMode = () => true;
/** true jika belum login: penghapusan langsung permanen (tidak perlu tombstone). */
export function setGuestCheck(fn) {
  guestMode = fn;
}

export async function saveEntry(entry) {
  const obj = { ...entry, id: entry.id || newId(), updatedAt: Date.now(), dirty: true };
  if (!obj.createdAt) obj.createdAt = obj.updatedAt;
  await db.put("entries", obj);
  onChange();
  return obj.id;
}

export async function saveTrip(trip) {
  const obj = { ...trip, id: trip.id || newId(), updatedAt: Date.now(), dirty: true };
  await db.put("trips", obj);
  onChange();
  return obj.id;
}

export async function savePhoto(id, photo, thumb) {
  await db.put("blobs", photo, "photo-" + id);
  await db.put("blobs", thumb, "thumb-" + id);
}

/** Hapus entri: blob lokal langsung dibuang; record jadi tombstone sampai terkirim ke cloud. */
export async function removeEntry(id) {
  const e = await db.get("entries", id);
  await db.del("blobs", "photo-" + id);
  await db.del("blobs", "thumb-" + id);
  if (!e) return;
  if (guestMode()) await db.del("entries", id);
  else await db.put("entries", { ...e, deleted: true, dirty: true, updatedAt: Date.now() });
  onChange();
}

export async function removeTrip(id) {
  const t = await db.get("trips", id);
  const all = await db.all("entries");
  for (const e of all) if (e.tripId === id && !e.deleted) await db.put("entries", { ...e, tripId: null, dirty: true, updatedAt: Date.now() });
  if (!t) return;
  if (guestMode()) await db.del("trips", id);
  else await db.put("trips", { ...t, deleted: true, dirty: true, updatedAt: Date.now() });
  onChange();
}

/** Ubah id angka lama (versi pertama web) menjadi UUID supaya unik di semua perangkat. */
export async function migrateNumericIds() {
  const entries = await db.all("entries");
  const trips = await db.all("trips");
  if (!entries.some((e) => typeof e.id === "number") && !trips.some((t) => typeof t.id === "number")) return;
  const tripMap = new Map();
  for (const t of trips) if (typeof t.id === "number") tripMap.set(t.id, newId());
  const entryMap = new Map();
  for (const e of entries) if (typeof e.id === "number") entryMap.set(e.id, newId());

  for (const t of trips) {
    const id = tripMap.get(t.id) || t.id;
    const coverId = entryMap.get(t.coverId) || t.coverId || null;
    if (id !== t.id) await db.del("trips", t.id);
    await db.put("trips", { ...t, id, coverId, dirty: true, updatedAt: t.updatedAt || Date.now() });
  }
  for (const e of entries) {
    const id = entryMap.get(e.id) || e.id;
    const tripId = tripMap.get(e.tripId) || e.tripId || null;
    if (id !== e.id) {
      for (const kind of ["photo", "thumb"]) {
        const b = await db.get("blobs", `${kind}-${e.id}`);
        if (b) {
          await db.put("blobs", b, `${kind}-${id}`);
          await db.del("blobs", `${kind}-${e.id}`);
        }
      }
      await db.del("entries", e.id);
    }
    await db.put("entries", { ...e, id, tripId, dirty: true, updatedAt: e.updatedAt || Date.now() });
  }
}
