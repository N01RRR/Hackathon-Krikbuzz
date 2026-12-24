-- Run once in Supabase: SQL Editor > New query > paste > Run.
create table if not exists public.predictions (
  id         uuid primary key,
  match_id   text not null,
  user_id    uuid not null references public.app_users(id) on delete cascade,
  innings_no integer not null,
  over_no    integer not null,                       -- 1-based, same numbering as a ball's "over"
  bucket     text not null check (bucket in ('0-5', '6-10', '11+')),
  points     integer,                                -- empty until the over has been scored
  scored_at  timestamptz,
  created_at timestamptz not null default now(),
  unique (match_id, user_id, innings_no, over_no)    -- one prediction per fan per over
);
create index if not exists predictions_match_idx on public.predictions (match_id, innings_no, over_no);
alter table public.predictions enable row level security;
