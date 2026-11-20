create table app_user (
  id            bigserial primary key,
  name          varchar(80)  not null,
  email         varchar(160) not null unique,
  password_hash varchar(100) not null,
  created_at    timestamptz  not null default now()
);

create table workspace (
  id          bigserial primary key,
  name        varchar(80) not null,
  invite_code varchar(12) not null unique,
  owner_id    bigint not null references app_user(id),
  created_at  timestamptz not null default now()
);

create table workspace_member (
  workspace_id bigint not null references workspace(id) on delete cascade,
  user_id      bigint not null references app_user(id) on delete cascade,
  role         varchar(10) not null check (role in ('OWNER','MEMBER')),
  joined_at    timestamptz not null default now(),
  primary key (workspace_id, user_id)
);

create table csv_file (
  id           bigserial primary key,
  workspace_id bigint not null references workspace(id) on delete cascade,
  file_name    varchar(200) not null,
  columns      jsonb not null,
  settings     jsonb not null default '{}',
  row_count    int not null default 0,
  uploaded_by  bigint not null references app_user(id),
  uploaded_at  timestamptz not null default now(),
  updated_at   timestamptz not null default now()
);
create index idx_csv_file_workspace on csv_file(workspace_id);

create table lead_row (
  id          bigserial primary key,
  file_id     bigint not null references csv_file(id) on delete cascade,
  position    int not null,
  data        jsonb not null,
  status      varchar(20),
  visited     boolean not null default false,
  version     int not null default 0,
  updated_by  bigint references app_user(id),
  updated_at  timestamptz not null default now(),
  deleted     boolean not null default false
);
create index idx_lead_row_file_updated on lead_row(file_id, updated_at);

create table user_file_progress (
  user_id        bigint not null references app_user(id) on delete cascade,
  file_id        bigint not null references csv_file(id) on delete cascade,
  last_row_index int not null default 0,
  primary key (user_id, file_id)
);

create table activity_log (
  id           bigserial primary key,
  workspace_id bigint not null references workspace(id) on delete cascade,
  file_id      bigint references csv_file(id) on delete set null,
  user_id      bigint not null references app_user(id),
  action       varchar(40) not null,
  details      varchar(300),
  created_at   timestamptz not null default now()
);
create index idx_activity_workspace on activity_log(workspace_id, created_at desc);
