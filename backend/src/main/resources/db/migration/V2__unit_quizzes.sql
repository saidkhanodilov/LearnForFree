-- Multiple-choice quiz at the end of each unit.

alter table units
    add column pass_percent integer not null default 70 check (pass_percent between 1 and 100);

create table quiz_questions (
    id             uuid primary key default gen_random_uuid(),
    unit_id        uuid not null references units (id) on delete cascade,
    prompt         text not null check (length(prompt) between 1 and 1000),
    -- JSON array of 2-6 answer strings, e.g. ["int", "String", "char"]
    options_json   text not null,
    correct_index  integer not null check (correct_index between 0 and 5),
    explanation    text not null default '',
    position       integer not null default 0
);
create index quiz_questions_unit_idx on quiz_questions (unit_id, position);

create table quiz_attempts (
    id          uuid primary key default gen_random_uuid(),
    user_id     uuid not null references profiles (id) on delete cascade,
    unit_id     uuid not null references units (id) on delete cascade,
    score       integer not null,
    total       integer not null,
    passed      boolean not null,
    created_at  timestamptz not null default now()
);
create index quiz_attempts_user_unit_idx on quiz_attempts (user_id, unit_id);

alter table quiz_questions enable row level security;
alter table quiz_attempts  enable row level security;
