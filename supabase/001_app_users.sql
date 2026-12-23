-- Run once in Supabase: SQL Editor > New query > paste > Run.
create table if not exists public.app_users (
  id                 uuid primary key,
  email              text not null unique,           -- stored in lower case by the backend
  name               text not null,
  password_hash      text not null,                  -- BCrypt hash, never the real password
  role               text not null default 'fan' check (role in ('fan', 'admin')),
  email_confirmed    boolean not null default false,
  confirm_token_hash text,                           -- SHA-256 of the emailed link token
  confirm_expires    timestamptz,
  created_at         timestamptz not null default now()
);

-- Supabase exposes tables to the internet through its Data API. Turning on Row Level Security with
-- no policies blocks that route completely. Our Spring backend connects directly and is not affected.
alter table public.app_users enable row level security;
