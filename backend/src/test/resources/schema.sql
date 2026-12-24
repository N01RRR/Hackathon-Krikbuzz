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
