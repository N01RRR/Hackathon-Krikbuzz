-- Run once in Supabase: SQL Editor > New query > paste > Run. Run it BEFORE restarting the backend.
-- Blocking, online status, and keeping a player's UID after they delete their account.
alter table public.app_users add column if not exists blocked boolean not null default false;
alter table public.app_users add column if not exists last_seen_at timestamptz;

-- Only a SHA-256 hash of the email is kept after deletion, never the address itself.
create table if not exists public.deleted_accounts (
  email_hash text primary key,
  uid        bigint not null
);
alter table public.deleted_accounts enable row level security;
