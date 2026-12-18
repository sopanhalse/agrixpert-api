-- M2: expert profiles, verification documents, admin sign-in (spec 3.6, 3.15).

-- Specializations: master data for expert profiles and, from M3, the expert-type suggestion.
-- Seed list is a placeholder pending review by agronomists (spec section 11).
create table specializations (
    id          uuid primary key,
    code        varchar(40) not null unique,
    names       jsonb       not null,
    sort_order  integer     not null default 0,
    active      boolean     not null default true,
    created_at  timestamptz not null,
    updated_at  timestamptz not null
);

insert into specializations (id, code, names, sort_order, created_at, updated_at)
select gen_random_uuid(), code, jsonb_build_object('en', en, 'hi', hi), ord, now(), now()
from (values
    ('PLANT_PATHOLOGY', 'Plant diseases',              'पौध रोग',                  10),
    ('ENTOMOLOGY',      'Insect pests',                'कीट',                      20),
    ('SOIL_SCIENCE',    'Soil and nutrition',          'मिट्टी और पोषण',             30),
    ('AGRONOMY',        'Crop management',             'फसल प्रबंधन',               40),
    ('HORTICULTURE',    'Fruits and vegetables',       'बागवानी',                   50),
    ('WATER_MANAGEMENT','Irrigation and water',        'सिंचाई और जल प्रबंधन',        60),
    ('WEED_SCIENCE',    'Weed management',             'खरपतवार प्रबंधन',            70),
    ('SEED_SCIENCE',    'Seeds and varieties',         'बीज और किस्में',              80),
    ('ORGANIC_FARMING', 'Organic and natural farming', 'जैविक और प्राकृतिक खेती',      90),
    ('POST_HARVEST',    'Post-harvest and storage',    'कटाई के बाद प्रबंधन और भंडारण', 100),
    ('FARM_MACHINERY',  'Farm machinery',              'कृषि यंत्र',                 110)
) as seed(code, en, hi, ord);

-- Verification statuses (spec 3.6). "Reactivated" is an action that returns a suspended expert to
-- VERIFIED; it is recorded in the audit log rather than kept as a separate status.
create table experts (
    id                   uuid primary key,
    user_id              uuid         not null unique references users (id),
    name                 varchar(120) not null,
    email                varchar(254),
    photo_media_id       uuid references media_objects (id),
    years_experience     integer      not null check (years_experience between 0 and 70),
    bio                  text         not null,
    organization         varchar(160),
    state                varchar(100) not null,
    district             varchar(100) not null,
    languages            varchar(8)[] not null,
    verification_status  varchar(30)  not null check (verification_status in
                             ('DRAFT', 'PENDING', 'UNDER_REVIEW', 'NEEDS_MORE_DOCUMENTS', 'VERIFIED', 'REJECTED',
                              'SUSPENDED')),
    -- Message shown to the expert: what documents are needed, or why they were rejected or suspended.
    status_note          text,
    submitted_at         timestamptz,
    verified_at          timestamptz,
    average_rating       numeric(3, 2),
    consultation_count   integer      not null default 0,
    created_at           timestamptz  not null,
    updated_at           timestamptz  not null
);
create index experts_status_idx on experts (verification_status, submitted_at);
create index experts_languages_idx on experts using gin (languages);

-- Value list owned by the expert row (replaced as a whole when the profile is saved).
create table expert_qualifications (
    expert_id       uuid         not null references experts (id) on delete cascade,
    sort_order      integer      not null,
    degree          varchar(160) not null,
    institution     varchar(200) not null,
    year_completed  integer check (year_completed between 1950 and 2100),
    primary key (expert_id, sort_order)
);

create table expert_specializations (
    expert_id          uuid not null references experts (id) on delete cascade,
    specialization_id  uuid not null references specializations (id),
    primary key (expert_id, specialization_id)
);
create index expert_specializations_spec_idx on expert_specializations (specialization_id);

create table expert_crops (
    expert_id  uuid not null references experts (id) on delete cascade,
    crop_id    uuid not null references crops (id),
    primary key (expert_id, crop_id)
);
create index expert_crops_crop_idx on expert_crops (crop_id);

-- Files are in the private, KMS-encrypted documents bucket. CHECKED = the admin verified this
-- document; the profile badge lists the types of checked documents.
create table expert_documents (
    id           uuid primary key,
    expert_id    uuid        not null references experts (id),
    type         varchar(40) not null check (type in
                     ('GOVERNMENT_ID', 'EDUCATION', 'PROFESSIONAL_CERTIFICATE', 'ORGANIZATION_AFFILIATION')),
    media_id     uuid        not null unique references media_objects (id),
    status       varchar(20) not null check (status in ('UPLOADED', 'CHECKED')),
    reviewed_by  uuid references users (id),
    reviewed_at  timestamptz,
    removed_at   timestamptz,
    created_at   timestamptz not null,
    updated_at   timestamptz not null
);
create index expert_documents_expert_idx on expert_documents (expert_id) where removed_at is null;

-- Admin sign-in: email + password + mandatory TOTP (spec 3.15). The TOTP secret is encrypted
-- (AES-GCM) with a key derived from the application secret.
create table admin_credentials (
    id                 uuid primary key,
    user_id            uuid         not null unique references users (id),
    email              varchar(254) not null unique,
    password_hash      varchar(100) not null,
    totp_secret_enc    varchar(200),
    totp_confirmed_at  timestamptz,
    last_totp_step     bigint,
    failed_attempts    integer      not null default 0,
    locked_until       timestamptz,
    last_login_at      timestamptz,
    created_at         timestamptz  not null,
    updated_at         timestamptz  not null
);

-- Second step of admin sign-in: a short-lived token proving the password was correct.
create table admin_login_challenges (
    id           uuid primary key,
    user_id      uuid        not null references users (id),
    token_hash   varchar(64) not null unique,
    expires_at   timestamptz not null,
    attempts     integer     not null default 0,
    consumed_at  timestamptz,
    created_at   timestamptz not null,
    updated_at   timestamptz not null
);
