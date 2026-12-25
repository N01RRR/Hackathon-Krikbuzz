-- Run once in Supabase: SQL Editor > New query > paste > Run. Run it BEFORE restarting the backend.
-- Live and demo deliveries and chat, so a restart loses nothing.
create table if not exists public.balls (
  match_id  text not null,
  seq       bigint not null,            -- keeps rising for a match, also across demo matches
  cycle     bigint not null,            -- which demo match; 0 for real matches
  ball_key  text not null,              -- stops the same delivery being stored twice
  data_json text not null,
  saved_at  timestamptz not null default now(),
  primary key (match_id, seq),
  unique (match_id, ball_key)
);
create table if not exists public.chat_messages (
  id         text primary key,
  match_id   text not null,
  sent_at    bigint not null,           -- milliseconds since 1970
  data_json  text not null
);
alter table public.balls enable row level security;
alter table public.chat_messages enable row level security;
