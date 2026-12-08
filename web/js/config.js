// Konfigurasi Supabase (sinkron cloud).
// URL dan anon key ini MEMANG publik (dipakai browser); keamanan data dijaga oleh
// Row Level Security di database (lihat supabase/schema.sql).
// JANGAN pernah menaruh service_role key di sini.
// Biarkan kosong untuk mode lokal saja (tanpa login & sinkron).
export const SUPABASE_URL = "https://yzqwlgblyxkivkmhcyxb.supabase.co";
export const SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inl6cXdsZ2JseXhraXZrbWhjeXhiIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTY1NjI1MDUsImV4cCI6MjExMjEzODUwNX0.KaF19mTOAoQMfxvpvaNXhQm6nRiEXMrZJF66-07LKiQ";
