# SnapMap Web

Versi web sementara dari SnapMap (PWA) supaya bisa dipakai di iPhone. HTML/CSS/JS biasa tanpa proses build.
Live: https://snapmap-web.vercel.app

## Data & sinkron

- Offline-first: semua data ditulis ke IndexedDB perangkat dulu, jadi aplikasi tetap jalan tanpa internet/tanpa login.
- Jika login (Supabase Auth, email + kata sandi), perubahan dikirim ke Supabase:
  tabel `trips` & `entries` + bucket privat `photos` (`<user_id>/<entry_id>.jpg` dan `_t.jpg` untuk thumbnail).
- Sinkron = pull (ambil baris dengan `server_updated_at` ≥ kursor) lalu push (upsert baris "dirty").
  Konflik diselesaikan dengan last-write-wins berdasarkan `updated_at` dari perangkat.
  Penghapusan dikirim sebagai tombstone (`deleted = true`).
- Row Level Security memastikan setiap akun hanya bisa membaca/mengubah datanya sendiri,
  sehingga anon key aman berada di kode web. **Jangan pernah memakai `service_role` key di web.**

## Mengaktifkan sinkron

1. Buat proyek di https://supabase.com (paket gratis).
2. Dashboard → **SQL Editor** → jalankan isi `supabase/schema.sql`.
3. **Authentication → URL Configuration**: isi *Site URL* dengan `https://snapmap-web.vercel.app`.
4. **Project Settings → API**: salin *Project URL* dan *anon public* key ke `js/config.js`.
5. Deploy ulang: `vercel deploy --prod` dari folder ini.
