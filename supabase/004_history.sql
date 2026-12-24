-- Run once in Supabase: SQL Editor > New query > paste > Run.
-- Completed matches and every delivery, so fans can review a match after it ends.
create table if not exists public.history_matches (
  id           text primary key,                     -- Sportmonks fixture id
  starts_at    timestamptz,
  search_text  text not null,                        -- lower-case teams, result and format, used by the search box
  summary_json text not null,                        -- teams, status, result text, scores per innings
  ball_count   integer not null default 0,
  saved_at     timestamptz not null default now()
);
create index if not exists history_matches_starts_idx on public.history_matches (starts_at desc);

create table if not exists public.history_balls (
  match_id  text not null references public.history_matches(id) on delete cascade,
  seq       bigint not null,                         -- 1, 2, 3 ... within the match
  data_json text not null,
  primary key (match_id, seq)
);

alter table public.history_matches enable row level security;
alter table public.history_balls enable row level security;
