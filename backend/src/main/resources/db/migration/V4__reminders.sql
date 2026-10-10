-- Daily learning reminders on phones (Web Push), plus each learner's time zone so
-- "today" and reminder times are computed in their local time.
-- Additive only: safe to apply to a live database.

alter table profiles
    add column time_zone        text not null default 'UTC',
    add column reminder_hour    integer not null default 19 check (reminder_hour between 0 and 23),
    add column reminders_enabled boolean not null default false,
    -- The last local day a reminder was sent. Claiming a day with a conditional update keeps
    -- two app instances from sending the same reminder twice.
    add column last_reminded_on date;

create index profiles_reminders_idx on profiles (reminders_enabled) where reminders_enabled;

-- One row per browser or device the learner has allowed notifications on.
create table push_subscriptions (
    id           uuid primary key default gen_random_uuid(),
    user_id      uuid not null references profiles (id) on delete cascade,
    endpoint     text not null unique,
    p256dh       text not null,
    auth_secret  text not null,
    created_at   timestamptz not null default now()
);
create index push_subscriptions_user_idx on push_subscriptions (user_id);

alter table push_subscriptions enable row level security;
