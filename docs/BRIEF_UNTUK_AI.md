# Brief Proyek SnapMap — untuk dimintai pendapat & inovasi

Halo! Saya mahasiswa yang sedang mengerjakan tugas akhir mata kuliah **Pemrograman Mobile** (Android).
Saya tidak melampirkan source code. Brief ini merangkum proyeknya. Tolong beri **pendapat kritis** dan
**ide inovasi** sesuai batasan di bawah.

---

## 1. Aplikasinya
**SnapMap — Geo-Tagging & Photo Travel Journal.** Jurnal perjalanan visual berbasis peta. Setiap foto otomatis
menyimpan **lokasi GPS, arah hadap kamera (kompas), waktu, kondisi cahaya, dan label isi foto dari AI**.
Foto dikelompokkan per **Trip** (misal "Jelajah Kota Lama Surabaya"), tampil sebagai marker di peta, dan punya
catatan jurnal yang drafnya bisa ditulis AI. Selama trip aktif, langkah kaki pengguna dihitung.
Uji coba lapangan dilakukan di **Surabaya** (Tugu Pahlawan, Kota Lama, Kembang Jepun, Suramadu, Kenjeran, dll).

## 2. Syarat tugas (WAJIB)
1. Mengimplementasikan seluruh materi praktikum: UI, navigasi, list, intent, permission, Room/SQLite, DataStore,
   kamera, sensor, maps & lokasi, REST API, service/background, notifikasi, MVVM.
2. **Minimal 3 sensor.** Rencana kami: GPS, kompas (magnetometer + accelerometer / rotation vector),
   step counter, accelerometer (shake to snap), dan light sensor.
3. **Fitur AI** sebagai nilai tambah: ML Kit Image Labeling (on-device, offline) dan Gemini API
   (caption jurnal multimodal + ringkasan trip).

## 3. Batasan
- Dikerjakan **1 orang**, waktu terbatas (skala tugas kuliah, bukan produk komersial).
- **Gratis**: tanpa billing. Peta memakai **osmdroid/OpenStreetMap**, bukan Google Maps.
- **Tanpa backend/server sendiri**. Data lokal di HP (Room). Firebase hanya opsional di akhir.
- Harus **bisa didemokan** saat presentasi dan uji lapangan, serta tidak crash di emulator tanpa sensor.
- UI berbahasa Indonesia.

## 4. Tech stack (sudah terpasang)
Kotlin · Jetpack Compose + Material 3 · MVVM + Repository · Hilt (KSP) · Navigation Compose · Room · DataStore ·
CameraX · FusedLocationProvider + Geocoder · osmdroid · ML Kit Image Labeling · Retrofit + kotlinx.serialization
(Gemini REST, model `gemini-2.5-flash`) · Coil · Coroutines/Flow.
Build: AGP 9.3.3, Gradle 9.5, Kotlin 2.2.10, minSdk 26, targetSdk 35.

## 5. Layar & fitur yang direncanakan
- **Onboarding** 3 halaman + permission bertahap dengan penjelasan.
- **Peta (beranda)**: marker berupa thumbnail bulat + panah arah hadap kamera, clustering, filter per trip/tag AI,
  banner trip aktif (durasi + langkah realtime), FAB kamera & impor galeri, shake to snap.
- **Kamera**: overlay kompas ("45° Timur Laut"), status akurasi GPS. Saat shutter ditekan, foto, lokasi,
  azimuth, lux, dan waktu diambil bersamaan.
- **Editor entry**: tag AI otomatis (ML Kit, diterjemahkan ke Bahasa Indonesia), judul, catatan, mood,
  tombol "✨ Buatkan dengan AI" (Gemini mengisi judul + caption + saran mood).
- **Detail entry**: foto zoom, mini-map, share.
- **Trip**: mulai/akhiri trip (foreground service + notifikasi persisten), detail trip dengan timeline per hari,
  peta dengan polyline rute, dan "✨ Ringkasan Trip" oleh Gemini.
- **Statistik**: total foto/trip/langkah, estimasi jarak, grafik foto per bulan (Canvas), top tag AI,
  arah hadap favorit.
- **Pengaturan**: toggle shake, tema otomatis dari sensor cahaya, pengingat "kamu sampai di tempat baru"
  (pindah ≥500 m dan belum memotret ≥15 menit), info sensor perangkat.

## 6. Progres saat ini
Dikerjakan per fase (0–9). **Fase 0 selesai**: setup project, tema, navigasi, dan UI shell yang
"segar & interaktif": bottom nav melayang berbentuk pill dengan animasi pegas + haptic, header gradien teal,
transisi tab bergeser, kartu dengan efek tekan dan animasi masuk bertahap, serta ilustrasi peta animasi
sebagai placeholder. Palet: teal `#0F766E` + oranye sunset `#F97316`.
Berikutnya: Fase 1 (Room/DataStore), lalu kamera & lokasi, peta, trip, sensor, AI on-device, Gemini,
statistik, dan polish.

---

## 7. Yang saya minta dari kamu
1. **Pendapat kritis**: bagian mana dari rencana ini yang lemah, berisiko gagal saat demo, atau berlebihan
   untuk tugas kuliah?
2. **5–10 ide inovasi** yang membuat SnapMap terasa unik dan "wow" saat presentasi. Untuk tiap ide, tuliskan:
   - deskripsi singkat,
   - sensor/AI/materi praktikum apa yang dipakai,
   - **effort** (kecil/sedang/besar) dan **dampak** saat demo (rendah/sedang/tinggi),
   - cara mendemokannya dalam ±30 detik.
   Utamakan ide yang memanfaatkan data unik kami (**arah kompas + lokasi + waktu + cahaya + label AI**),
   gratis, offline-friendly, dan realistis untuk 1 orang.
3. **Inspirasi UI/UX**: aplikasi atau pola desain yang bisa ditiru agar jurnal perjalanan terasa hidup
   (animasi, micro-interaction, cara menampilkan peta & timeline).
4. Ide yang **relevan dengan Surabaya / konteks lokal Indonesia**.

Jawab dalam Bahasa Indonesia, dan urutkan ide dari rasio dampak/effort terbaik.
