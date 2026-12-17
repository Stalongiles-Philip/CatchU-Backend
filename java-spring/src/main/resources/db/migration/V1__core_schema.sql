-- Keep in step with python-fastapi's migrations/versions/0001_core_schema.py.

create table cities (
    id           bigint primary key,
    name         text not null,
    state        text not null,
    country_code text not null
);

create table users (
    id                  uuid primary key,
    display_name        text,
    city_id             bigint references cities (id),
    onboarding_complete boolean not null default false,
    created_at          timestamptz not null default now(),
    constraint users_onboarded_have_name_and_city
        check (not onboarding_complete or (display_name is not null and city_id is not null))
);

-- user_id knows friend_id. Every friendship is stored once in each direction.
create table connections (
    user_id    uuid not null references users (id) on delete cascade,
    friend_id  uuid not null references users (id) on delete cascade,
    created_at timestamptz not null default now(),
    primary key (user_id, friend_id),
    constraint connections_not_self check (user_id <> friend_id)
);

create table meetings (
    id           uuid primary key,
    organizer_id uuid not null references users (id),
    title        text not null,
    place_name   text not null,
    starts_at    timestamptz not null,
    status       text not null,
    created_at   timestamptz not null default now(),
    constraint meetings_status_known
        check (status in ('PROPOSED', 'CONFIRMED', 'COMPLETED', 'CANCELLED'))
);

create table meeting_participants (
    meeting_id uuid not null references meetings (id) on delete cascade,
    user_id    uuid not null references users (id),
    rsvp       text not null,
    primary key (meeting_id, user_id),
    constraint participants_rsvp_known
        check (rsvp in ('PENDING', 'ACCEPTED', 'DECLINED', 'MAYBE'))
);

create index meeting_participants_by_user on meeting_participants (user_id);
