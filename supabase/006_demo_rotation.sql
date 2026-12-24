-- Run once in Supabase: SQL Editor > New query > paste > Run.
-- What the demo is replaying now, and which completed matches were removed to keep the archive small.
create table if not exists public.demo_state (
  id         integer primary key,
  source_id  text not null,           -- 'demo' or a history_matches id
  started_at bigint not null          -- seconds since 1970
);
create table if not exists public.history_pruned (
  id        text primary key,
  starts_at timestamptz
);
alter table public.demo_state enable row level security;
alter table public.history_pruned enable row level security;
