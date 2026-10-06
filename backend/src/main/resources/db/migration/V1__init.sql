-- LearnForFree schema. Lives in its own "lff" schema, which Supabase does NOT
-- expose through its auto-generated REST API, so the only way in is the Java
-- backend. RLS is enabled on every table with no policies as defence in depth:
-- if the schema is ever exposed by mistake, anon/authenticated roles see nothing.

create table profiles (
    id            uuid primary key references auth.users (id) on delete cascade,
    email         text not null unique,
    full_name     text not null default '',
    role          text not null default 'student' check (role in ('student', 'admin')),
    created_at    timestamptz not null default now(),
    last_seen_at  timestamptz not null default now()
);

create table skills (
    id           uuid primary key default gen_random_uuid(),
    slug         text not null unique check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    title        text not null check (length(title) between 1 and 120),
    summary      text not null default '',
    description  text not null default '',
    level        text not null default 'Beginner',
    accent       text not null default '#1F6F50' check (accent ~ '^#[0-9A-Fa-f]{6}$'),
    published    boolean not null default false,
    position     integer not null default 0,
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now()
);

create table units (
    id        uuid primary key default gen_random_uuid(),
    skill_id  uuid not null references skills (id) on delete cascade,
    title     text not null check (length(title) between 1 and 120),
    summary   text not null default '',
    position  integer not null default 0
);
create index units_skill_idx on units (skill_id, position);

create table lessons (
    id                  uuid primary key default gen_random_uuid(),
    unit_id             uuid not null references units (id) on delete cascade,
    title               text not null check (length(title) between 1 and 160),
    kind                text not null check (kind in ('VIDEO', 'ARTICLE', 'RESOURCES')),
    body                text not null default '',
    video_storage_path  text,
    video_mime          text,
    video_url           text,
    duration_seconds    integer,
    position            integer not null default 0,
    created_at          timestamptz not null default now(),
    updated_at          timestamptz not null default now()
);
create index lessons_unit_idx on lessons (unit_id, position);

create table resources (
    id            uuid primary key default gen_random_uuid(),
    lesson_id     uuid not null references lessons (id) on delete cascade,
    title         text not null,
    file_name     text not null,
    storage_path  text not null,
    mime_type     text not null,
    size_bytes    bigint not null,
    created_at    timestamptz not null default now()
);
create index resources_lesson_idx on resources (lesson_id);

create table lesson_progress (
    user_id       uuid not null references profiles (id) on delete cascade,
    lesson_id     uuid not null references lessons (id) on delete cascade,
    completed_at  timestamptz not null default now(),
    primary key (user_id, lesson_id)
);
create index lesson_progress_lesson_idx on lesson_progress (lesson_id);

alter table profiles        enable row level security;
alter table skills          enable row level security;
alter table units           enable row level security;
alter table lessons         enable row level security;
alter table resources       enable row level security;
alter table lesson_progress enable row level security;
