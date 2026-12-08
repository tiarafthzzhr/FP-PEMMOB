# SnapMap

**Aplikasi Geo-Tagging & Photo Travel Journal** — tugas akhir Pemrograman Mobile.
Spesifikasi lengkap ada di dokumen spesifikasi SnapMap; proyek dikerjakan per fase.

## Status

- [x] Fase 0 — Setup project (version catalog, Hilt, tema, navigasi + bottom navigation)
- [x] Fase 1 — Data layer (Room, DataStore, PhotoFileManager, repository, 17 unit test lulus)
- [x] Fase 2 — Onboarding, permission, kamera (CameraX), lokasi + nama tempat, editor entri dasar
- [ ] Fase 3 — Peta
- [ ] Fase 4 — Trip
- [ ] Fase 5 — Sensor
- [ ] Fase 6 — AI on-device
- [ ] Fase 7 — AI cloud (Gemini)
- [ ] Fase 8 — Statistik, pengingat, Settings lengkap
- [ ] Fase 9 — Polish & data contoh

## Fitur tambahan yang disetujui (di luar spesifikasi awal)

Hasil diskusi ide inovasi (disetujui 5 Des 2026: **Paket A + B**).

**Paket A — dikerjakan di fasenya**
| Fitur | Fase |
|---|---|
| Data landmark Surabaya (`assets/landmarks.json`, ±20 tempat) — dipakai fitur di bawah | 3 |
| Stempel Paspor Surabaya (foto dalam radius ±150 m dari landmark → stempel + animasi + getar, halaman koleksi) | 4–5 |
| Kerucut pandang berdasarkan FOV kamera + "tap titik di peta → foto yang mengarah ke titik ini" | 5 |
| Arah kiblat di overlay kompas | 5 |
| Micro-interaction: chip 📍🧭☀️🏷️ setelah memotret, getar halus saat kompas melewati U/T/S/B | 5 |
| Simpan ISO, exposure time, dan aperture dari EXIF → hitung EV (sensor cahaya ada di depan HP) | 1–2 |
| Caption Gemini paham konteks (landmark terdekat + arah + waktu + EV) | 7 |
| Pilihan gaya caption: Formal / Santai / Suroboyoan | 7 |

**Paket B — di akhir (Fase 9+) bila waktu cukup**
- Golden hour & label cahaya ("Melawan cahaya / Cahaya samping / Cahaya depan") dari posisi matahari (offline).
- Replay Trip (polyline tergambar beranimasi, foto muncul di titiknya).
- Trip Wrapped (kartu story ringkasan trip yang bisa dibagikan).

**Tidak diambil:** Then & Now / Lensa Waktu (effort besar, risiko hak cipta foto arsip).
**Catatan demo:** jangan bulk-download tile OSM (melanggar kebijakan tile); cukup buka area demo sebelumnya
agar tile tersimpan di cache. Untuk emulator gunakan Extended Controls (rute GPX, sensor virtual).

## Cara build

1. Buka folder proyek di **Android Studio** (File → Open).
2. Pastikan Gradle JDK = 17 atau lebih baru (Settings → Build Tools → Gradle → Gradle JDK, mis. *jbr-17/21*).
3. Tunggu Gradle sync selesai, lalu Run ▶ ke emulator/HP.
4. Dari terminal (setelah wrapper tersedia): `./gradlew assembleDebug`.

## API key Gemini

Tambahkan di `local.properties` (file ini tidak di-commit):

```
GEMINI_API_KEY=isi_key_kamu
```

Key dibaca saat build dan diekspos sebagai `BuildConfig.GEMINI_API_KEY`. Jika kosong, fitur Gemini
dinonaktifkan dan aplikasi tetap berjalan. Setelah mengubah key, lakukan *Sync* / rebuild.

## Catatan Keputusan

- **Bagikan Jurnal** (permintaan tambahan): kartu Polaroid, Poster Lokasi, dan Poster Rute digambar dengan
  Canvas Android lalu dibagikan via `ACTION_SEND` + FileProvider, atau disimpan ke `Pictures/SnapMap`
  (MediaStore; izin penyimpanan hanya di Android 8–9). Peta di poster adalah capture MapView osmdroid yang
  bisa diatur pengguna. Rute "ikuti jalan" memakai server demo publik OSRM (tanpa key, klien HTTP terpisah
  dari Gemini); bisa dimatikan, dan otomatis jatuh ke garis lurus jika offline.

- **Route navigasi** memakai `sealed class Screen(route: String)` (bukan type-safe navigation berbasis
  serialization) agar sederhana dan mudah dijelaskan; argumen route ditambahkan per fase.
- **Versi library** dikunci di `gradle/libs.versions.toml`: AGP 9.3.3, Gradle 9.5.0 (wrapper), Kotlin 2.2.10,
  KSP 2.3.6, Hilt 2.60.1 (versi pertama yang mendukung DSL baru AGP 9), Compose BOM, CameraX 1.7.0,
  `compileSdk`/`targetSdk` 36 (CameraX 1.7 mewajibkan compileSdk 36).
- **DSL baru AGP 9 + Kotlin bawaan AGP**: plugin `org.jetbrains.kotlin.android` tidak dipakai lagi, dan flag
  kompatibilitas lama di `gradle.properties` dihapus (memakai default AGP 9).
- **JVM daemon Gradle** = JDK 17 (`gradle/gradle-daemon-jvm.properties`), dengan plugin
  `foojay-resolver-convention` agar JDK bisa diunduh otomatis bila belum ada.
- **Output build di luar OneDrive**: OneDrive mengunci file hasil build ("Unable to delete directory"), sehingga
  `build.gradle.kts` root memindahkan folder build ke `%LOCALAPPDATA%\SnapMapBuild\`.
  APK debug ada di `%LOCALAPPDATA%\SnapMapBuild\app\outputs\apk\debug\app-debug.apk`.
  Library untuk fase berikutnya sudah didaftarkan di catalog, tetapi baru ditambahkan ke `app/build.gradle.kts`
  pada fasenya masing-masing.
- **Ikon Material** memakai `material-icons-extended` (untuk ikon seperti `Map`, `Luggage`, `AutoAwesome`).
- **Unit test** (`./gradlew testDebugUnitTest`): tes DAO memakai Room in-memory + Robolectric (tanpa emulator).
  Memakai mode SQLite LEGACY karena loader SQLite native Robolectric gagal pada path Windows yang mengandung
  spasi (`C:\Users\TIARA F.A`).
- **Draft foto kamera** disimpan sementara di memori (`CaptureDraftStore`, kunci = path foto) agar route editor
  tetap `entry_editor?photoPath=...`. Jika proses aplikasi mati sebelum disimpan, editor tetap bisa menyimpan
  foto tanpa metadata (lokasi bisa diambil ulang dengan "Pakai lokasi saat ini").
- **Lokasi saat memotret**: kamera menyalakan GPS akurasi tinggi tiap 2 detik hanya selama layar kamera terlihat;
  saat shutter ditekan dipakai fix terakhir (≤ 30 detik) atau minta lokasi baru (timeout 10 detik).
- **Orientasi** `MainActivity` dikunci portrait (dibutuhkan perhitungan kompas di Fase 5).
- **Robolectric** disimulasikan di SDK 35 (`app/src/test/resources/robolectric.properties`) karena SDK 36 butuh Java 21.
- **Tabel tambahan** di luar spesifikasi awal (untuk Paket A): kolom `iso`, `exposureTimeSec`, `apertureFNumber`
  di `photo_entries` (hitung EV, lihat `util/ExposureUtil`), dan tabel `stamps` (Stempel Paspor).
- **Aturan satu trip aktif** dijaga di `TripRepository.startTrip` (cek + insert dalam satu transaksi).
- **Pengaturan tema**: toggle "tema otomatis" dan pilihan "Otomatis" digabung menjadi satu `ThemeMode.AUTO`.
- **Gaya UI**: bottom navigation melayang (pill) dengan animasi pegas + haptic, header gradien teal,
  transisi antar tab bergeser sesuai arah, kartu dengan efek tekan (`Modifier.pressScale`) dan animasi masuk
  bertahap (`StaggeredItem`). Komponen ini ada di `ui/components/` dan dipakai ulang di fase berikutnya.
- **Tab Peta di Fase 0** memakai ilustrasi peta (Canvas) sebagai pengganti sementara sampai osmdroid dipasang di Fase 3.
- **Ikon aplikasi** sementara berupa adaptive icon vektor (pin lokasi); dipoles di Fase 9.
