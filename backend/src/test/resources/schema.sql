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
