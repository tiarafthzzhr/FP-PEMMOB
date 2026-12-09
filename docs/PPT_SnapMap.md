# Teks PPT — SnapMap (Final Project Pemrograman Mobile)

Urutan mengikuti template ITS "TEMPLATE PPT VERSI 1 Mobile 2026" (18 halaman).
Tiap slide: **Judul**, **Subjudul** (baris tebal), **Isi**, dan saran gambar untuk kotak abu-abu.
Ganti bagian dalam [kurung siku].

---

## Slide 1 — Cover
- **Judul:** SNAPMAP
- **Subjudul:** Jurnal Perjalanan Bergeotag Berbasis Sensor & AI
- **Nama:** [Nama anggota 1], [Nama anggota 2], [Nama anggota 3] — Kelompok 26
- **NIP/NRP:** [NRP masing-masing]

## Slide 2 — Cover alternatif (pilih salah satu dari slide 1/2)
Isi sama dengan Slide 1.

---

## Slide 3 — Table of Content
1. Background Aplikasi
2. Sensor yang Digunakan
3. Fungsi Sensor
4. Code secara Fungsi
5. UI/UX Aplikasi
6. Demo Product

---

## Slide 4 — Background Aplikasi
- **Subjudul:** Foto perjalanan banyak, tapi ceritanya cepat terlupa.

- **Isi:**
  Saat jalan-jalan kita memotret ratusan foto, tapi galeri hanya menyimpannya berurutan waktu.
  Kita lupa *di mana* foto diambil, *menghadap ke mana*, dan *rute* apa yang dilewati.
  SnapMap adalah jurnal perjalanan yang otomatis menempelkan lokasi GPS, arah kompas, dan waktu
  ke setiap foto, lalu menampilkannya sebagai pin di peta. Satu perjalanan dikumpulkan menjadi
  *Trip* lengkap dengan rute, jumlah langkah, dan cerita singkat buatan AI. Hasilnya bisa
  dibagikan sebagai kartu Polaroid atau poster rute ala Google Maps.

---

## Slide 5 — Sensor (minimal 4)
- **Judul:** 5 Sensor Utama SnapMap
- **Subjudul:** Setiap sensor punya tugas nyata, bukan sekadar pajangan.

- **Isi:**
  1. **GPS / Lokasi:** koordinat setiap foto & pelacakan rute trip.
  2. **Magnetometer + Accelerometer (Rotation Vector):** kompas arah hadap kamera & arah kiblat.
  3. **Accelerometer:** goyangkan HP untuk langsung membuka kamera (*shake to snap*).
  4. **Step Counter / Step Detector:** menghitung langkah selama trip.
  5. **Light Sensor:** tema gelap/terang otomatis mengikuti cahaya sekitar.

  Ditambah **kamera** (CameraX) yang membaca ISO, *exposure*, dan *aperture* untuk nilai EV foto.

---

## Slide 6 — Maps (GPS)
- **Judul:** Maps & GPS
- **Subjudul:** Setiap foto otomatis menjadi pin di peta.

- **Isi:**
  SnapMap memakai **OpenStreetMap (osmdroid)**, sehingga gratis dan tanpa API key. Lokasi diambil dari
  **Fused Location Provider** (GPS + Wi-Fi + seluler) dengan akurasi ±5 m, lalu diubah menjadi nama
  tempat lewat *reverse geocoding* (mis. "Lapangan Perpustakaan ITS, Keputih"). Foto yang berdekatan
  dikelompokkan (*clustering*) supaya peta tetap rapi. Untuk trip, titik-titik foto disambung menjadi
  rute mengikuti jalan menggunakan **OSRM**. Kalau GPS tidak tersedia, pengguna bisa memilih lokasi
  manual dengan menggeser pin di peta.

- **Gambar:** screenshot layar Peta dengan pin foto di ITS.

---

## Slide 7 — Sensor 2: Kompas (Magnetometer + Accelerometer)
- **Isi:**
  Sensor *Rotation Vector* (gabungan magnetometer, accelerometer, dan giroskop) menghasilkan
  **azimuth**, yaitu arah hadap HP dalam derajat. Nilainya dihaluskan dengan *low-pass filter*
  (AngleSmoother, α = 0,15) agar jarum kompas tidak bergetar. Azimuth dipakai untuk tiga hal:
  (1) menyimpan arah hadap kamera saat memotret ("0° Utara"), (2) menampilkan **arah kiblat**
  di layar kamera, dan (3) fitur **"foto yang menghadap titik ini"**, yaitu mencari foto yang kerucut
  pandangnya (azimuth ± ½ *field of view* kamera) mengarah ke lokasi yang dipilih di peta.

- **Gambar:** screenshot layar kamera dengan kompas & label Kiblat.

---

## Slide 8 — Sensor 3: Accelerometer & Step Counter
- **Subjudul:** Gerakan tubuh menjadi input aplikasi.

- **Kolom kiri — Accelerometer (Shake to Snap):**
  Accelerometer membaca percepatan sumbu x, y, z. SnapMap menghitung gaya-G
  √(x² + y² + z²) / 9,81. Jika melebihi **2,7 G**, HP dianggap digoyang dan kamera langsung
  terbuka dengan getaran sebagai tanda. Ada jeda minimal 1 detik antar-goyangan supaya tidak
  terpicu berulang. Fitur ini bisa dinyalakan atau dimatikan di Pengaturan.

- **Kolom kanan — Step Counter:**
  Selama trip aktif, *foreground service* membaca **Step Counter** (total langkah sejak HP menyala)
  dan menghitung selisihnya menjadi langkah trip. Kalau HP tidak punya Step Counter, dipakai
  **Step Detector** sebagai cadangan. Jumlah langkah disimpan ke database setiap 30 detik atau setiap
  50 langkah, dan tampil di notifikasi serta statistik trip.

- **Gambar (kotak abu bawah):** detail trip (jumlah langkah, jarak, durasi).

---

## Slide 9 — Sensor 4: Light Sensor
- **Isi:**
  Sensor cahaya membaca intensitas cahaya sekitar dalam satuan **lux**. Pada mode tema
  *Otomatis*, SnapMap berganti ke **tema gelap saat < 10 lux** dan kembali **terang saat > 30 lux**.
  Rentang 10–30 lux sengaja dibuat sebagai *histeresis* supaya tema tidak berkedip bolak-balik
  ketika cahaya berada di ambang batas (mis. di bawah lampu redup).

- **Poin 1 — Pengingat Tempat Baru (GPS + Notifikasi):**
  Saat trip aktif, service memantau lokasi. Jika pengguna sudah berpindah **≥ 500 m** dari foto
  terakhir, belum memotret **≥ 15 menit**, dan pengingat terakhir sudah **≥ 30 menit** lalu,
  SnapMap mengirim notifikasi "Kamu di tempat baru, abadikan momennya!" lengkap dengan nama tempat.

- **Gambar (kotak kanan):** perbandingan tema terang vs gelap, atau notifikasi pengingat.

---

## Slide 10 — Code (Arsitektur)
- **Subjudul:** Kotlin + Jetpack Compose dengan arsitektur MVVM.

- **Isi:**
  Aplikasi ditulis dengan **Kotlin** dan **Jetpack Compose**. Lapisan data memakai **Room**
  (database lokal: foto, trip, tag, stempel), **DataStore** (pengaturan), dan **Retrofit**
  (Gemini & OSRM). **Hilt** menyuntikkan dependensi ke setiap ViewModel. Logika sensor dipisah
  menjadi fungsi murni sehingga bisa diuji dengan **54 unit test** (semuanya lulus).

- **Poin 1 — Sensor sebagai Flow:**
  Setiap sensor dibungkus `callbackFlow`, jadi listener otomatis dilepas saat layar ditutup
  dan baterai lebih hemat.

- **Poin 2 — AI yang aman:**
  ML Kit mengenali isi foto di perangkat (offline). Gemini membuat judul & cerita dengan konteks
  lokasi dan landmark terdekat. API key disimpan di `local.properties`, tidak di kode sumber.

- **Kotak kuning:** "Kode sumber: github.com/tiarafthzzhr/FP-PEMMOB"
- **Gambar (kotak abu kiri):** diagram alur UI → ViewModel → Repository → Room / Sensor / API.

---

## Slide 11 — Code 2 (cuplikan kode)
Tempel screenshot kode di 3 kotak abu-abu, dengan keterangan di bawahnya:

1. **SensorLogic.kt (ShakeLogic):**
   Menghitung gaya-G dari accelerometer. Jika > 2,7 G dan sudah lewat 1 detik dari goyangan
   sebelumnya, fungsi mengembalikan `true` dan kamera dibuka.

2. **TripTrackingService.kt:**
   *Foreground service* yang tetap berjalan saat layar mati. Service ini mencatat lokasi & langkah
   selama trip, memperbarui notifikasi, dan memicu pengingat tempat baru.

3. **PosterRenderer.kt:**
   Menggambar kartu Polaroid & poster rute langsung di `Canvas` (foto, judul, peta, pin bernomor),
   lalu dibagikan lewat *share intent* atau disimpan ke galeri `Pictures/SnapMap`.

---

## Slide 12 — UI/UX
- **Isi:**
  Desain SnapMap mengutamakan **peta sebagai layar utama**, karena inti aplikasi adalah "di mana
  momen ini terjadi". Navigasi cukup 4 tab (Peta, Trip, Statistik, Pengaturan) dengan *bottom bar*
  melayang. Tombol utama **Ambil Foto** selalu terlihat. Animasi ringan (*press scale*, *staggered list*)
  membuat aplikasi terasa hidup. Tema terang/gelap otomatis mengikuti sensor cahaya.

- **Poin 1 — Tangkap Cepat:**
  Satu tap (atau goyang HP) langsung ke kamera. Lokasi, arah, waktu, dan trip aktif terisi otomatis,
  jadi pengguna cukup menekan Simpan.

- **Poin 2 — Bantuan AI:**
  Tombol "✨ Buatkan dengan AI" mengisi judul & catatan. Ada pilihan gaya bahasa Formal, Santai,
  atau Suroboyoan.

- **Poin 3 — Siap Dibagikan:**
  Kartu Polaroid, Poster Lokasi, dan Poster Rute ala Google Maps bisa langsung dikirim ke medsos
  atau disimpan di HP.

---

## Slide 13 — Demo Fungsi
- **Subjudul:** Alur demo: dari memotret sampai berbagi poster rute.

- **Isi:**
  Demo dilakukan di emulator/HP Android dengan skenario jalan-jalan di Surabaya: mulai trip di
  kampus ITS, memotret beberapa tempat, lalu membagikan rutenya. Untuk pengguna iPhone tersedia
  versi web: **snapmap-web.vercel.app**.

- **Sub Headline:** 4 Langkah Demo
  1. **Mulai Trip:** buat trip baru, service mulai menghitung langkah & memantau lokasi.
  2. **Ambil Foto:** tampil kompas & kiblat. Lokasi "Lapangan Perpustakaan ITS" terisi otomatis.
  3. **Buatkan dengan AI:** Gemini menulis judul & cerita, lalu simpan. Pin muncul di peta.
  4. **Bagikan:** pilih Poster Rute, lalu simpan ke galeri atau kirim ke WhatsApp/Instagram.

- **Gambar:** screenshot poster rute/Poster Lokasi hasil aplikasi.

---

## Slide 14–16 — Slide kosong (cadangan)
Bisa dipakai untuk:
- **Statistik:** grafik foto per hari, jarak total, dan tempat favorit.
- **Paspor Surabaya:** stempel otomatis saat foto diambil dekat landmark (mis. Tugu Pahlawan).
- **Versi Web:** sinkron online lewat Supabase, untuk iPhone.

---

## Slide 17 — Terima Kasih
- **Judul:** TERIMA KASIH
- **Label kuning:** Kelompok 26 — SnapMap

## Slide 18 — Logo ITS (penutup)
Tidak perlu diubah.
