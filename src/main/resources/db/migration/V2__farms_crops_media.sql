-- M1: farms, crop master data, crop cycles, activities, uploaded media, Farm Health Record events.

-- Crop master data. Names per language in JSON so adding Marathi needs no migration.
create table crops (
    id          uuid primary key,
    code        varchar(40)  not null unique,
    names       jsonb        not null,
    category    varchar(30)  not null,
    sort_order  integer      not null default 0,
    active      boolean      not null default true,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null
);

create table crop_varieties (
    id          uuid primary key,
    crop_id     uuid         not null references crops (id),
    name        varchar(120) not null,
    created_at  timestamptz  not null,
    updated_at  timestamptz  not null,
    unique (crop_id, name)
);

-- Uploaded files. Created PENDING when an upload URL is issued, ATTACHED once a record uses it.
create table media_objects (
    id             uuid primary key,
    owner_user_id  uuid         not null references users (id),
    purpose        varchar(40)  not null,
    object_key     varchar(300) not null unique,
    content_type   varchar(100) not null,
    size_bytes     bigint,
    status         varchar(20)  not null check (status in ('PENDING', 'ATTACHED')),
    attached_at    timestamptz,
    created_at     timestamptz  not null,
    updated_at     timestamptz  not null
);
create index media_objects_owner_idx on media_objects (owner_user_id, created_at desc);

create sequence farm_code_seq start 1;

-- Location is stored on the farm (1:1); the separate farm_locations table from the first-pass ER
-- diagram added nothing.
create table farms (
    id                uuid primary key,
    owner_user_id     uuid          not null references users (id),
    farm_code         varchar(20)   not null unique,
    name              varchar(120)  not null,
    state             varchar(100)  not null,
    district          varchar(100)  not null,
    taluka            varchar(100)  not null,
    village           varchar(100)  not null,
    latitude          numeric(9, 6) check (latitude between -90 and 90),
    longitude         numeric(9, 6) check (longitude between -180 and 180),
    area              numeric(10, 2) not null check (area > 0),
    area_unit         varchar(20)   not null,
    soil_type         varchar(30),
    irrigation_type   varchar(30),
    water_source      varchar(30),
    tenure            varchar(30),
    deleted_at        timestamptz,
    created_at        timestamptz   not null,
    updated_at        timestamptz   not null
);
create index farms_owner_idx on farms (owner_user_id) where deleted_at is null;

create table soil_reports (
    id           uuid primary key,
    farm_id      uuid        not null references farms (id),
    media_id     uuid        not null references media_objects (id),
    report_date  date        not null,
    notes        text,
    created_at   timestamptz not null,
    updated_at   timestamptz not null
);
create index soil_reports_farm_idx on soil_reports (farm_id);

create table crop_cycles (
    id                     uuid primary key,
    farm_id                uuid           not null references farms (id),
    crop_id                uuid           not null references crops (id),
    variety                varchar(120),
    area                   numeric(10, 2) not null check (area > 0),
    area_unit              varchar(20)    not null,
    sowing_date            date           not null,
    expected_harvest_date  date,
    seed_source            varchar(120),
    irrigation_method      varchar(30),
    stage                  varchar(30)    not null,
    previous_crop          varchar(120),
    status                 varchar(20)    not null check (status in ('ACTIVE', 'CLOSED')),
    closed_at              timestamptz,
    yield_quantity         numeric(12, 2),
    yield_unit             varchar(20),
    cost_inr               numeric(12, 2),
    revenue_inr            numeric(12, 2),
    created_at             timestamptz    not null,
    updated_at             timestamptz    not null,
    check (expected_harvest_date is null or expected_harvest_date >= sowing_date)
);
create index crop_cycles_farm_idx on crop_cycles (farm_id, sowing_date desc);

create table crop_activities (
    id             uuid primary key,
    cycle_id       uuid        not null references crop_cycles (id),
    type           varchar(30) not null,
    activity_date  date        not null,
    notes          text,
    media_id       uuid references media_objects (id),
    created_by     uuid        not null references users (id),
    created_at     timestamptz not null,
    updated_at     timestamptz not null
);
create index crop_activities_cycle_idx on crop_activities (cycle_id, activity_date desc, created_at desc);

-- Farm Health Record (spec 3.13): append-only timeline per farm.
create table farm_events (
    id           uuid primary key,
    farm_id      uuid        not null references farms (id),
    event_type   varchar(50) not null,
    entity_type  varchar(40) not null,
    entity_id    uuid        not null,
    actor_id     uuid,
    payload      jsonb       not null default '{}',
    occurred_at  timestamptz not null,
    created_at   timestamptz not null,
    updated_at   timestamptz not null
);
create index farm_events_farm_idx on farm_events (farm_id, occurred_at desc);

create trigger farm_events_append_only before update or delete on farm_events
    for each row execute function reject_modification();

-- Seed crops. PLACEHOLDER list pending expert review (spec section 11): replace with the RFP list.
insert into crops (id, code, names, category, sort_order, created_at, updated_at)
select gen_random_uuid(), code, jsonb_build_object('en', en, 'hi', hi), category, ord, now(), now()
from (values
    ('COTTON',      'Cotton',          'कपास',        'FIBRE',      10),
    ('SOYBEAN',     'Soybean',         'सोयाबीन',     'OILSEED',    20),
    ('WHEAT',       'Wheat',           'गेहूँ',        'CEREAL',     30),
    ('PADDY',       'Paddy (Rice)',    'धान',         'CEREAL',     40),
    ('MAIZE',       'Maize',           'मक्का',        'CEREAL',     50),
    ('JOWAR',       'Jowar (Sorghum)', 'ज्वार',        'CEREAL',     60),
    ('BAJRA',       'Bajra (Pearl millet)', 'बाजरा',  'CEREAL',     70),
    ('TUR',         'Tur (Pigeon pea)', 'अरहर (तुअर)', 'PULSE',      80),
    ('GRAM',        'Gram (Chickpea)', 'चना',         'PULSE',      90),
    ('MOONG',       'Moong (Green gram)', 'मूंग',      'PULSE',     100),
    ('URAD',        'Urad (Black gram)', 'उड़द',       'PULSE',     110),
    ('GROUNDNUT',   'Groundnut',       'मूंगफली',      'OILSEED',   120),
    ('MUSTARD',     'Mustard',         'सरसों',        'OILSEED',   130),
    ('SUGARCANE',   'Sugarcane',       'गन्ना',        'CASH',      140),
    ('ONION',       'Onion',           'प्याज',        'VEGETABLE', 150),
    ('TOMATO',      'Tomato',          'टमाटर',       'VEGETABLE', 160),
    ('POTATO',      'Potato',          'आलू',         'VEGETABLE', 170),
    ('CHILLI',      'Chilli',          'मिर्च',        'VEGETABLE', 180),
    ('BRINJAL',     'Brinjal',         'बैंगन',        'VEGETABLE', 190),
    ('CAULIFLOWER', 'Cauliflower',     'फूलगोभी',      'VEGETABLE', 200),
    ('GRAPES',      'Grapes',          'अंगूर',        'FRUIT',     210),
    ('POMEGRANATE', 'Pomegranate',     'अनार',        'FRUIT',     220),
    ('BANANA',      'Banana',          'केला',        'FRUIT',     230),
    ('MANGO',       'Mango',           'आम',          'FRUIT',     240),
    ('ORANGE',      'Orange',          'संतरा',        'FRUIT',     250),
    ('TURMERIC',    'Turmeric',        'हल्दी',        'SPICE',     260),
    ('OTHER',       'Other',           'अन्य',        'OTHER',     999)
) as seed(code, en, hi, category, ord);
