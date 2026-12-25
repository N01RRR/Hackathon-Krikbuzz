create table if not exists app_users (
  id uuid primary key,
  email varchar(255) not null unique,
  name varchar(255) not null,
  password_hash varchar(255) not null,
  role varchar(20) not null default 'fan',
  email_confirmed boolean not null default false,
  confirm_token_hash varchar(255),
  confirm_expires timestamp with time zone,
  confirm_attempts integer not null default 0,
  created_at timestamp with time zone default current_timestamp
);

create table if not exists predictions (
  id uuid primary key,
  match_id varchar(100) not null,
  user_id uuid not null references app_users(id) on delete cascade,
  innings_no integer not null,
  over_no integer not null,
  bucket varchar(10) not null,
  points integer,
  scored_at timestamp with time zone,
  created_at timestamp with time zone default current_timestamp,
  unique (match_id, user_id, innings_no, over_no)
);

create table if not exists history_matches (
  id varchar(100) primary key,
  starts_at timestamp with time zone,
  search_text varchar(4000) not null,
  summary_json clob not null,
  ball_count integer not null default 0,
  saved_at timestamp with time zone default current_timestamp
);

create table if not exists history_balls (
  match_id varchar(100) not null references history_matches(id) on delete cascade,
  seq bigint not null,
  data_json clob not null,
  primary key (match_id, seq)
);

create table if not exists demo_state (id integer primary key, source_id varchar(100) not null, started_at bigint not null);
create table if not exists history_pruned (id varchar(100) primary key, starts_at timestamp with time zone);

alter table app_users add column if not exists uid bigint generated always as identity (start with 10000001);
alter table app_users add column if not exists username varchar(40);
alter table app_users add column if not exists avatar_v bigint;
create table if not exists user_avatars (
  user_id uuid primary key references app_users(id) on delete cascade,
  content_type varchar(40) not null,
  data varbinary(20480) not null
);
alter table app_users add column if not exists blocked boolean not null default false;
alter table app_users add column if not exists last_seen_at timestamp with time zone;
create table if not exists deleted_accounts (email_hash varchar(64) primary key, uid bigint not null);
create table if not exists demo_match (id varchar(100) primary key, home_json text, away_json text, max_overs integer);
create table if not exists demo_balls (seq bigint primary key, data_json text not null);
create table if not exists balls (match_id varchar(100) not null, seq bigint not null, cycle bigint not null,
    ball_key varchar(300) not null, data_json text not null,
    saved_at timestamp with time zone default current_timestamp not null,
    primary key (match_id, seq), unique (match_id, ball_key));
create table if not exists chat_messages (id varchar(100) primary key, match_id varchar(100) not null,
    sent_at bigint not null, data_json text not null);
