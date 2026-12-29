-- M3 part 2: expert availability, ranking inputs and platform settings (spec 3.7, 3.8).

alter table experts
    -- What the expert chose. Outside their working hours they are shown as offline whatever this says.
    add column availability_status      varchar(20) not null default 'OFFLINE'
        check (availability_status in ('AVAILABLE', 'BUSY', 'OFFLINE')),
    -- Filled by reviews (M5) and consultations (M4).
    add column review_count             integer     not null default 0,
    add column median_response_minutes  integer;

-- One period per weekday (1 = Monday), in Indian time. No rows: the expert set no hours.
create table expert_working_hours (
    expert_id   uuid     not null references experts (id) on delete cascade,
    weekday     smallint not null check (weekday between 1 and 7),
    start_time  time     not null,
    end_time    time     not null,
    primary key (expert_id, weekday),
    check (start_time < end_time)
);

create table app_settings (
    key         varchar(60) primary key,
    value       jsonb       not null,
    created_at  timestamptz not null,
    updated_at  timestamptz not null
);

-- Proposed weights, in the order of spec 3.8. minReviews: below this, the rating counts as average.
-- fullExperienceYears: more years than this add nothing.
insert into app_settings (key, value, created_at, updated_at)
values ('expert_ranking', '{
  "weights": {"CROP": 30, "SPECIALIZATION": 25, "LANGUAGE": 15, "AVAILABILITY": 10, "RATING": 9,
              "RESPONSE_TIME": 6, "EXPERIENCE": 5},
  "minReviews": 3,
  "fullExperienceYears": 20
}', now(), now());
