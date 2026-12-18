# agrixpert-api — working rules

Spring Boot backend for AgriXpert. Product spec and decisions live in the **agrixpert-docs** repo
(`spec.md`, `adr/`). Related repos: agrixpert-mobile, agrixpert-admin, agrixpert-infra.

## Source of truth in this repo

- `docs/er-diagram.md` and `docs/openapi.yaml` change in the same commit as the code.
  `docs/openapi.yaml` is generated, never edited by hand: `./gradlew test -Popenapi.export`.
- If behaviour in the spec changes, open a PR in agrixpert-docs too and link it from this PR.

## API contract

- `/api/v1` changes are **additive only**: add fields and endpoints; never remove or rename fields or
  change their meaning. Old app versions stay on farmers' phones for months. A breaking change needs
  `/api/v2`.
- To publish a contract for the apps: tag `api-vX.Y.Z`. The release workflow attaches `openapi.yaml`;
  mobile and admin pin that tag in their `API_VERSION` file.

## Rules

- Modular monolith (Spring Modulith). Each top-level package under `com.agrixpert` is a module.
  Other modules may only use types in a module's base package; `internal` is private. No
  cross-module table access; use the public interface or an application event. `ModularityTests`
  enforces this.
- Every endpoint has role guards (`@PreAuthorize`) and ownership checks in the service. Every write to
  a sensitive entity is audit-logged through `AuditLog`, in the same transaction.
- Errors: throw `ApiException` with a stable `code`. New codes also need translations in
  agrixpert-mobile (`src/i18n/locales`).
- Mark always-present response fields `@Schema(requiredMode = REQUIRED)` so the generated
  TypeScript types are exact.
- No payment code in v1. Keep `fee_amount` nullable.
- The expert-type suggestion stays rule-based. Never generate pesticide or other chemical recommendations.
- Schema changes are new Flyway migrations (`V2__...sql`); never edit an applied migration.
- Add tests with each module and run the full suite before calling a module done.
- Work one module at a time. When finished, summarize what exists, what is mocked and what questions remain.

## Commands

```sh
docker compose --profile api up -d --build   # Postgres + API in Docker (no JDK 21 needed)
docker compose up -d              # local Postgres only, then:
./gradlew bootRun                 # API on :8080; OTP codes are printed in the log ([DEV SMS])
./gradlew test                    # tests (Testcontainers needs Docker)
./gradlew test -Popenapi.export   # also rewrites docs/openapi.yaml
```

Swagger UI: http://localhost:8080/swagger-ui
