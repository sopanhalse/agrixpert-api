# ER diagram (for review before feature development)

Generated from spec section 4. **Review this before M1 starts** and record changes here and in the
spec in the same commit. Sections marked ✅ exist (Flyway migrations `V1__identity_and_audit.sql`,
`V2__farms_crops_media.sql`, `V3__experts_and_admin.sql`);
the rest are planned and get their own migration in the milestone that builds them.

Every table also has `id uuid PK`, `created_at`, `updated_at` (omitted below for space).

## Identity, audit (M0 ✅)

```mermaid
erDiagram
    users ||--o| farmers : "has profile (FARMER)"
    users ||--o{ user_sessions : "signed in on"
    users ||--o{ consents : "records"
    users ||--o{ device_tokens : "push to (M4)"
    users ||--o{ audit_logs : "actor of"

    users {
        varchar mobile UK "E.164"
        varchar role "ADMIN, or the choice made in an older app version; else null"
        varchar language "en|hi|mr"
        varchar status "ACTIVE|SUSPENDED|DELETED"
        timestamptz deleted_at
    }
    farmers {
        uuid user_id FK,UK
        varchar name
        varchar state
        varchar district
        varchar taluka
        varchar village
        varchar email "optional"
        int experience_years "optional"
    }
    otp_challenges {
        varchar mobile
        varchar device_id
        varchar code_hash "HMAC-SHA256"
        timestamptz expires_at
        int attempts
        timestamptz consumed_at
        varchar ip
    }
    user_sessions {
        uuid user_id FK
        varchar device_id
        varchar role "FARMER|EXPERT acted in; null = users.role"
        varchar refresh_hash UK "SHA-256"
        varchar previous_refresh_hash "reuse detection"
        timestamptz expires_at
        timestamptz revoked_at
    }
    consents {
        uuid user_id FK
        varchar type
        boolean granted
        varchar policy_version
        timestamptz recorded_at "append-only"
    }
    device_tokens {
        uuid user_id FK
        varchar token
        varchar platform
    }
    audit_logs {
        uuid actor_id
        varchar action
        varchar entity_type
        varchar entity_id
        jsonb before
        jsonb after
        text reason
        varchar ip "append-only"
    }
```

## Farms, crops and media (M1 ✅)

Built in `V2__farms_crops_media.sql`. Changes from the first draft, agreed during M1:

- Location is stored on `farms` itself (no `farm_locations` table): a farm has exactly one location,
  so a separate table only added a join.
- Farms point to `users` (`owner_user_id`) rather than `farmers`, so ownership checks need no join.
- Files go through `media_objects` (presigned upload → attach). `soil_reports` and `crop_activities`
  reference a media row instead of storing an S3 key.
- `crops.names` is jsonb (`{"en": "Cotton", "hi": "कपास", "mr": "कापूस"}`) so a new language needs no migration.
  The 27 seeded crops are placeholders pending agronomist review.
- Archived farms are soft-deleted (`deleted_at`); their history stays in `farm_events`.

```mermaid
erDiagram
    users ||--o{ farms : owns
    users ||--o{ media_objects : uploads
    farms ||--o{ soil_reports : has
    farms ||--o{ crop_cycles : grows
    crops ||--o{ crop_varieties : has
    crops ||--o{ crop_cycles : "crop of"
    crop_cycles ||--o{ crop_activities : logs
    media_objects |o--o| soil_reports : "file of"
    media_objects |o--o| crop_activities : "photo of"
    farms ||--o{ farm_events : "timeline (append-only)"

    farms {
        uuid owner_user_id FK
        varchar farm_code UK "FRM-000123"
        varchar name
        varchar state
        varchar district
        varchar taluka
        varchar village
        numeric latitude "only with LOCATION consent"
        numeric longitude
        numeric area
        varchar area_unit "ACRE|HECTARE|GUNTHA|BIGHA"
        varchar soil_type
        varchar irrigation_type
        varchar water_source
        varchar tenure
        timestamptz deleted_at "archived"
    }
    media_objects {
        uuid owner_user_id FK
        varchar purpose "CROP_ACTIVITY_PHOTO|SOIL_REPORT"
        varchar object_key UK "S3 key"
        varchar content_type "checked by sniffing"
        bigint size_bytes
        varchar status "PENDING|ATTACHED"
    }
    soil_reports {
        uuid farm_id FK
        uuid media_id FK
        date report_date
        text notes
    }
    crops {
        varchar code UK
        jsonb names "per language"
        varchar category
        int sort_order
        boolean active
    }
    crop_varieties {
        uuid crop_id FK
        varchar name
    }
    crop_cycles {
        uuid farm_id FK
        uuid crop_id FK
        varchar variety
        numeric area
        varchar area_unit
        date sowing_date
        date expected_harvest_date
        varchar seed_source
        varchar irrigation_method
        varchar stage
        varchar previous_crop
        varchar status "ACTIVE|CLOSED"
        timestamptz closed_at
        numeric yield_quantity "optional, on close"
        varchar yield_unit
        numeric cost_inr
        numeric revenue_inr
    }
    crop_activities {
        uuid cycle_id FK
        varchar type
        date activity_date
        text notes
        uuid media_id FK "optional photo"
        uuid created_by FK
    }
    farm_events {
        uuid farm_id FK
        varchar event_type
        varchar entity_type
        uuid entity_id
        uuid actor_id
        jsonb payload
        timestamptz occurred_at "append-only"
    }
```

## Experts and admin sign-in (M2 ✅)

Built in `V3__experts_and_admin.sql`. Changes from the first draft, agreed during M2:

- Crops of expertise are their own join table (`expert_crops`) instead of an optional `crop_id` on
  `expert_specializations`: the profile asks for specializations and crops separately (spec 3.6).
- `languages` is a `varchar[]` on `experts` (GIN-indexed for the language filter).
- `expert_qualifications` is a value list owned by the expert row, keyed by `(expert_id, sort_order)`.
- Documents reference `media_objects` (private KMS bucket) instead of a raw S3 key; the per-document
  admin note became `experts.status_note`, the one message the expert sees.
- "Reactivated" is an action that returns a suspended expert to `VERIFIED` and is kept in the audit
  log, not a status of its own.
- Admin sign-in adds `admin_credentials` (bcrypt password, AES-GCM-encrypted TOTP secret, lockout)
  and `admin_login_challenges` (the short-lived token between the password and TOTP steps).
- `expert_availability` moves to M3 with discovery.

```mermaid
erDiagram
    users ||--o| experts : "has profile (EXPERT)"
    users ||--o| admin_credentials : "signs in with (ADMIN)"
    users ||--o{ admin_login_challenges : ""
    experts ||--o{ expert_qualifications : has
    experts ||--o{ expert_specializations : has
    specializations ||--o{ expert_specializations : ""
    experts ||--o{ expert_crops : covers
    crops ||--o{ expert_crops : ""
    experts ||--o{ expert_documents : uploads
    media_objects ||--o| expert_documents : "file of"
    media_objects |o--o| experts : "photo of"

    experts {
        uuid user_id FK,UK
        varchar name
        varchar email "never shown to farmers"
        uuid photo_media_id FK
        int years_experience
        text bio
        varchar organization
        varchar state
        varchar district
        varchar_array languages
        varchar verification_status "DRAFT|PENDING|UNDER_REVIEW|NEEDS_MORE_DOCUMENTS|VERIFIED|REJECTED|SUSPENDED"
        text status_note "admin message to the expert"
        timestamptz submitted_at
        timestamptz verified_at
        numeric average_rating
        int consultation_count
    }
    specializations {
        varchar code UK
        jsonb names "per language"
        int sort_order
        boolean active
    }
    expert_qualifications {
        uuid expert_id PK,FK
        int sort_order PK
        varchar degree
        varchar institution
        int year_completed
    }
    expert_documents {
        uuid expert_id FK
        varchar type "GOVERNMENT_ID|EDUCATION|PROFESSIONAL_CERTIFICATE|ORGANIZATION_AFFILIATION"
        uuid media_id FK,UK "private KMS bucket"
        varchar status "UPLOADED|CHECKED"
        uuid reviewed_by FK
        timestamptz reviewed_at
        timestamptz removed_at "soft delete"
    }
    admin_credentials {
        uuid user_id FK,UK
        varchar email UK
        varchar password_hash "bcrypt"
        varchar totp_secret_enc "AES-GCM"
        timestamptz totp_confirmed_at
        bigint last_totp_step "replay guard"
        int failed_attempts
        timestamptz locked_until
    }
    admin_login_challenges {
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        int attempts
        timestamptz consumed_at
    }
```

## Problems and availability (M3)

```mermaid
erDiagram
    experts ||--o{ expert_availability : sets
    problem_categories ||--o{ category_specialization_map : ""
    specializations ||--o{ category_specialization_map : ""
    crops ||--o{ category_specialization_map : "optional"
    crop_cycles ||--o{ problems : "reported on"
    problem_categories ||--o{ problems : ""
    problems ||--o{ problem_media : has

    expert_availability {
        uuid expert_id FK
        varchar status
        smallint weekday
        time from_time
        time to_time
    }
    category_specialization_map {
        uuid category_id FK
        uuid crop_id "nullable"
        uuid specialization_id FK
    }
    problems {
        uuid farm_id FK
        uuid cycle_id FK
        uuid category_id FK
        text description
        jsonb answers
        uuid suggested_specialization_id
    }
    problem_media {
        uuid problem_id FK
        varchar type
        varchar file_key
    }
```

## Consultations, advisories, reviews (M4–M5) and platform (M6)

```mermaid
erDiagram
    problems ||--o{ consultations : "requested for"
    experts ||--o{ consultations : handles
    farmers ||--o{ consultations : requests
    consultations ||--o{ consultation_messages : contains
    consultations ||--o{ advisories : produces
    advisories |o--o| advisories : "supersedes"
    advisories ||--o{ follow_ups : schedules
    consultations ||--o| reviews : "rated by"
    users ||--o{ notifications : receives
    users ||--o{ support_tickets : raises

    consultations {
        uuid problem_id FK
        uuid farmer_id FK
        uuid expert_id FK
        varchar status
        timestamptz requested_at
        timestamptz accepted_at
        timestamptz completed_at
        timestamptz expires_at
        numeric fee_amount "nullable, unused in v1"
        jsonb context_snapshot
    }
    consultation_messages {
        uuid consultation_id FK
        uuid sender_id
        varchar type
        text body
        varchar media_key
        timestamptz delivered_at
        timestamptz read_at
    }
    advisories {
        uuid consultation_id FK
        uuid farm_id FK
        varchar crop
        varchar stage
        text problem
        text assessment
        varchar severity
        text actions
        text application_details
        text precautions
        date follow_up_date
        text escalation_condition
        varchar status "DRAFT|ISSUED"
        int version
        uuid supersedes_id
        timestamptz issued_at
    }
    follow_ups {
        uuid advisory_id FK
        date due_date
        varchar status
        varchar farmer_response "IMPROVED|SAME|WORSE"
        text note
        varchar media_key
        timestamptz responded_at
    }
    reviews {
        uuid consultation_id FK,UK
        uuid farmer_id FK
        uuid expert_id FK
        smallint knowledge
        smallint response_time
        smallint communication
        smallint usefulness
        smallint overall
        text text
        varchar status
    }
    notifications {
        uuid user_id FK
        varchar type
        jsonb payload
        timestamptz read_at
    }
    support_tickets {
        uuid user_id FK
        varchar subject
        text body
        varchar status
    }
    app_settings {
        varchar key UK
        jsonb value
    }
```

## Review questions

1. Should `farmers.main_crops` and farm size from registration (spec 3.1, optional) be stored on `farmers`, or derived from `farms`/`crop_cycles`? Proposed: derive, don't duplicate.
2. `consents` is per user, not per farm. Is one "share with experts" consent enough, or should it be per consultation?
3. `crops.name_hi` vs translation tables: two columns are simpler while there are two languages; adding Marathi means a migration. Proposed: a `translations jsonb` column instead.
4. `farm_events` will be the largest table. Partitioning is not needed for the pilot.
