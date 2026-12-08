-- SnapMap: skema database Supabase untuk sinkron data web (dan Android nanti).
-- Jalankan sekali di Supabase Dashboard → SQL Editor → New query → Run.
-- Setiap baris dikunci ke pemiliknya (Row Level Security): pengguna hanya bisa
-- membaca/mengubah datanya sendiri, walaupun anon key terlihat di kode web.

-- ---------- Tabel ----------
create table if not exists public.trips (
  id                text primary key,                 -- UUID dibuat di perangkat (offline-first)
  user_id           uuid not null default auth.uid() references auth.users (id) on delete cascade,
  title             text not null,
  start_time        bigint not null,                  -- epoch milidetik
  end_time          bigint,
  cover_id          text,
  updated_at        bigint not null,                  -- waktu ubah di perangkat (penentu konflik)
  deleted           boolean not null default false,   -- tombstone agar penghapusan ikut tersinkron
  server_updated_at timestamptz not null default now()
);

create table if not exists public.entries (
  id                text primary key,
  user_id           uuid not null default auth.uid() references auth.users (id) on delete cascade,
  trip_id           text,
  title             text,
  note              text,
  mood              text,
  tags              text[] not null default '{}',
  lat               double precision,
  lng               double precision,
  place             text,
  azimuth           real,
  taken_at          bigint not null,
  created_at        bigint,
  updated_at        bigint not null,
  deleted           boolean not null default false,
  server_updated_at timestamptz not null default now()
);

create index if not exists trips_user_sync_idx   on public.trips   (user_id, server_updated_at);
create index if not exists entries_user_sync_idx on public.entries (user_id, server_updated_at);

-- Waktu server diperbarui otomatis setiap insert/update. Dipakai sebagai kursor "ambil perubahan
-- sejak terakhir sinkron", jadi aman walaupun jam di tiap HP berbeda.
create or replace function public.touch_server_updated_at()
returns trigger language plpgsql as $$
begin
  new.server_updated_at := now();
  return new;
end $$;

drop trigger if exists trips_touch on public.trips;
create trigger trips_touch before insert or update on public.trips
  for each row execute function public.touch_server_updated_at();

drop trigger if exists entries_touch on public.entries;
create trigger entries_touch before insert or update on public.entries
  for each row execute function public.touch_server_updated_at();

-- ---------- Row Level Security ----------
alter table public.trips   enable row level security;
alter table public.entries enable row level security;

drop policy if exists "trips milik sendiri" on public.trips;
create policy "trips milik sendiri" on public.trips
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

drop policy if exists "entries milik sendiri" on public.entries;
create policy "entries milik sendiri" on public.entries
  for all to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

-- ---------- Penyimpanan foto (privat) ----------
-- Path file: <user_id>/<entry_id>.jpg dan <user_id>/<entry_id>_t.jpg (thumbnail)
insert into storage.buckets (id, name, public)
values ('photos', 'photos', false)
on conflict (id) do nothing;

drop policy if exists "foto: baca milik sendiri" on storage.objects;
create policy "foto: baca milik sendiri" on storage.objects
  for select to authenticated
  using (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "foto: unggah milik sendiri" on storage.objects;
create policy "foto: unggah milik sendiri" on storage.objects
  for insert to authenticated
  with check (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "foto: ubah milik sendiri" on storage.objects;
create policy "foto: ubah milik sendiri" on storage.objects
  for update to authenticated
  using (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);

drop policy if exists "foto: hapus milik sendiri" on storage.objects;
create policy "foto: hapus milik sendiri" on storage.objects
  for delete to authenticated
  using (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);
