-- Teachers, learning paths, learning objectives and announcements.
-- Additive: existing data keeps working. Courses without an owner go to the first admin,
-- so nothing becomes unmanageable.

-- 1. Teacher role.
alter table profiles drop constraint if exists profiles_role_check;
alter table profiles add constraint profiles_role_check check (role in ('student', 'teacher', 'admin'));

-- 2. Which announcements each learner has already seen (drives the unread badge).
alter table profiles add column last_seen_announcements_at timestamptz not null default now();

-- 3. Every course has an owner (the teacher who made it). Only the owner and admins may edit it.
alter table skills add column owner_id uuid references profiles (id) on delete set null;
create index skills_owner_idx on skills (owner_id);
update skills
   set owner_id = (select id from profiles where role = 'admin' order by created_at limit 1)
 where owner_id is null;

-- 4. Learning objectives: what a learner is expected to know by the end of a course.
create table objectives (
    id         uuid primary key default gen_random_uuid(),
    skill_id   uuid not null references skills (id) on delete cascade,
    text       text not null check (length(text) between 1 and 300),
    position   integer not null default 0
);
create index objectives_skill_idx on objectives (skill_id, position);

-- Lessons are tagged with the objectives they teach.
create table lesson_objectives (
    lesson_id    uuid not null references lessons (id) on delete cascade,
    objective_id uuid not null references objectives (id) on delete cascade,
    primary key (lesson_id, objective_id)
);
create index lesson_objectives_objective_idx on lesson_objectives (objective_id);

-- 5. Learning paths: an ordered list of courses that a learner works through.
create table learning_paths (
    id          uuid primary key default gen_random_uuid(),
    slug        text not null unique check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    title       text not null check (length(title) between 1 and 120),
    summary     text not null default '',
    owner_id    uuid references profiles (id) on delete set null,
    published   boolean not null default false,
    position    integer not null default 0,
    created_at  timestamptz not null default now(),
    updated_at  timestamptz not null default now()
);

create table learning_path_courses (
    path_id   uuid not null references learning_paths (id) on delete cascade,
    skill_id  uuid not null references skills (id) on delete cascade,
    position  integer not null default 0,
    primary key (path_id, skill_id)
);
create index learning_path_courses_order_idx on learning_path_courses (path_id, position);

-- 6. Announcements sent by admins to students, teachers or everyone.
create table announcements (
    id          uuid primary key default gen_random_uuid(),
    title       text not null check (length(title) between 1 and 120),
    body        text not null check (length(body) between 1 and 1000),
    link        text not null default '' check (length(link) <= 300),
    audience    text not null check (audience in ('all', 'students', 'teachers')),
    created_by  uuid references profiles (id) on delete set null,
    created_at  timestamptz not null default now()
);
create index announcements_created_idx on announcements (created_at desc);

alter table objectives             enable row level security;
alter table lesson_objectives      enable row level security;
alter table learning_paths         enable row level security;
alter table learning_path_courses  enable row level security;
alter table announcements          enable row level security;
