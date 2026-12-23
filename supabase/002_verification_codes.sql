-- Run once in Supabase: SQL Editor > New query > paste > Run.
-- Counts wrong tries on the emailed verification code.
alter table public.app_users add column if not exists confirm_attempts integer not null default 0;
