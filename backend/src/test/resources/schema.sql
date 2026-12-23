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
