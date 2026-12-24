-- Run once in Supabase: SQL Editor > New query > paste > Run. Run it BEFORE restarting the backend.
-- Player IDs, usernames and profile pictures. Existing accounts get a player ID automatically.
alter table public.app_users add column if not exists uid bigint generated always as identity (start with 10000001);
alter table public.app_users add column if not exists username text;
alter table public.app_users add column if not exists avatar_v bigint;   -- empty until a picture is uploaded
create unique index if not exists app_users_uid_idx on public.app_users (uid);

create table if not exists public.user_avatars (
  user_id      uuid primary key references public.app_users(id) on delete cascade,
  content_type text not null,
  data         bytea not null check (octet_length(data) <= 20480)
);
alter table public.user_avatars enable row level security;
