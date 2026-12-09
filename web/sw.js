// Service worker: simpan file aplikasi supaya SnapMap tetap terbuka walau sinyal lemah.
// Tile peta OSM sengaja TIDAK di-cache massal (sesuai kebijakan penggunaan tile OSM).
const CACHE = "snapmap-v10";
const SHELL = [
  "./",
  "index.html",
  "css/style.css",
  "js/app.js",
  "js/db.js",
  "js/media.js",
  "js/geo.js",
  "js/poster.js",
  "js/store.js",
  "js/sync.js",
  "js/config.js",
  "manifest.webmanifest",
  "icons/icon-180.png",
  "icons/icon-192.png",
  "https://unpkg.com/leaflet@1.9.4/dist/leaflet.css",
  "https://unpkg.com/leaflet@1.9.4/dist/leaflet.js",
];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (e) => {
  e.waitUntil(
    caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== "GET") return;
  const isShell = url.origin === location.origin || url.hostname === "unpkg.com";
  if (!isShell) return; // tile, OSRM, Nominatim, font: langsung ke jaringan
  // Network-first: versi terbaru dipakai saat online, cache saat offline
  e.respondWith(
    fetch(e.request)
      .then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(e.request, copy));
        }
        return res;
      })
      .catch(() => caches.match(e.request).then((r) => r || caches.match("index.html")))
  );
});
