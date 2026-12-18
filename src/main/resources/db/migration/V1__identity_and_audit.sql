-- M0: identity, sessions, consents, audit.
-- Conventions (spec section 4): UUID keys, created_at/updated_at on every table, timestamptz in UTC,
-- mobile numbers in E.164.

create table users (
    id          uuid primary key,
    mobile      varchar(16)  not null unique,
    role        varchar(16)  check (role in ('FARMER', 'EXPERT', 'ADMIN')),
    language    varchar(8)   not null default 'en',
    status      varchar(16)  not null default 'ACTIVE' check (status in ('ACTIVE', 'SUSPENDED', 'DELETED')),
    deleted_at  timestamptz,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null
);

-- Farmer registration (spec 3.1). Optional main crops and farm size arrive with crop master data in M1.
create table farmers (
    id                uuid primary key,
    user_id           uuid         not null unique references users (id),
    name              varchar(120) not null,
    state             varchar(100) not null,
    district          varchar(100) not null,
    taluka            varchar(100) not null,
    village           varchar(100) not null,
    email             varchar(254),
    experience_years  integer check (experience_years between 0 and 80),
    created_at        timestamptz  not null,
    updated_at        timestamptz  not null
);

create table otp_challenges (
    id           uuid primary key,
    mobile       varchar(16)  not null,
    device_id    varchar(100) not null,
    code_hash    varchar(64)  not null,
    expires_at   timestamptz  not null,
    attempts     integer      not null default 0,
    consumed_at  timestamptz,
    ip           varchar(45),
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null
);
create index otp_challenges_mobile_created_idx on otp_challenges (mobile, created_at desc);
create index otp_challenges_device_created_idx on otp_challenges (device_id, created_at desc);

create table user_sessions (
    id                     uuid primary key,
    user_id                uuid         not null references users (id),
    device_id              varchar(100) not null,
    device_name            varchar(120),
    refresh_hash           varchar(64)  not null unique,
    previous_refresh_hash  varchar(64),
    expires_at             timestamptz  not null,
    last_used_at           timestamptz,
    revoked_at             timestamptz,
    created_at             timestamptz  not null,
    updated_at             timestamptz  not null
);
create index user_sessions_user_idx on user_sessions (user_id) where revoked_at is null;
create index user_sessions_previous_hash_idx on user_sessions (previous_refresh_hash);

-- Append-only: a change of mind is a new row. The latest row per (user, type) is the current state.
create table consents (
    id              uuid primary key,
    user_id         uuid        not null references users (id),
    type            varchar(40) not null,
    granted         boolean     not null,
    policy_version  varchar(20) not null,
    recorded_at     timestamptz not null,
    created_at      timestamptz not null,
    updated_at      timestamptz not null
);
create index consents_user_type_idx on consents (user_id, type, recorded_at desc);

create table audit_logs (
    id           uuid primary key,
    actor_id     uuid,
    actor_role   varchar(16),
    action       varchar(80)  not null,
    entity_type  varchar(60)  not null,
    entity_id    varchar(60),
    before       jsonb,
    after        jsonb,
    reason       text,
    ip           varchar(45),
    occurred_at  timestamptz  not null,
    created_at   timestamptz  not null,
    updated_at   timestamptz  not null
);
create index audit_logs_entity_idx on audit_logs (entity_type, entity_id);
create index audit_logs_occurred_idx on audit_logs (occurred_at desc);

-- Enforce append-only tables in the database itself, not just in code.
create function reject_modification() returns trigger language plpgsql as $$
begin
    raise exception '% is append-only', tg_table_name;
end;
$$;

create trigger audit_logs_append_only before update or delete on audit_logs
    for each row execute function reject_modification();
create trigger consents_append_only before update or delete on consents
    for each row execute function reject_modification();
