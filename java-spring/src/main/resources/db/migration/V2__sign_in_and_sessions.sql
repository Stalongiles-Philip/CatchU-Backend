-- Sign-in with Google and Facebook (plan Day 26) and refresh tokens (plan Day 24).

alter table users
    add column email      text,
    add column avatar_url text;

-- One row per way of signing in to an account. Owned by the user module.
create table auth_identities (
    id              uuid primary key,
    user_id         uuid not null references users (id) on delete cascade,
    provider        text not null,
    -- The provider's id for the person: Google's "sub", Facebook's app-scoped user id.
    subject         text not null,
    email           text,
    -- Only Google says whether it checked the email. Facebook emails count as unverified.
    email_verified  boolean not null default false,
    created_at      timestamptz not null default now(),
    last_sign_in_at timestamptz not null default now(),
    constraint auth_identities_provider_known check (provider in ('PHONE', 'GOOGLE', 'FACEBOOK')),
    constraint auth_identities_one_per_subject unique (provider, subject)
);

create index auth_identities_by_user on auth_identities (user_id);
-- Finds the account to join when someone signs in with a new provider but a verified email
-- that is already known.
create index auth_identities_by_verified_email on auth_identities (lower(email)) where email_verified;

-- Refresh tokens are stored as SHA-256 hashes. Every sign-in starts a family; each refresh
-- replaces the token with a new one in the same family. Presenting a used token again revokes
-- the whole family. Owned by the auth module.
create table refresh_tokens (
    id         uuid primary key,
    user_id    uuid not null references users (id) on delete cascade,
    family_id  uuid not null,
    token_hash bytea not null unique,
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    used_at    timestamptz,
    revoked_at timestamptz
);

create index refresh_tokens_by_family on refresh_tokens (family_id);
create index refresh_tokens_by_user on refresh_tokens (user_id);
