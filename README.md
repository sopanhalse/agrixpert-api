# agrixpert-api

Backend for AgriXpert: Java 21, Spring Boot 4 (Spring Modulith), PostgreSQL 16, deployed on AWS ECS
Fargate in Mumbai.

| | |
|---|---|
| Spec and decisions | agrixpert-docs |
| Data model | [docs/er-diagram.md](docs/er-diagram.md) |
| API contract | [docs/openapi.yaml](docs/openapi.yaml), published per `api-v*` release |
| Infrastructure | agrixpert-infra |

## Run locally

With Docker only (no JDK needed):

```sh
docker compose --profile api up -d --build   # Postgres + API on http://localhost:8080
docker compose logs -f api                   # OTP codes appear as [DEV SMS]
docker compose --profile api down            # stop (add -v to wipe the database)
```

With JDK 21 (faster edit-run cycle):

```sh
docker compose up -d     # Postgres only
./gradlew bootRun
```

Log in from the mobile app with any valid Indian mobile number; the OTP is printed in the API log.

## Release and deploy

| Action | Result |
|---|---|
| Push to `main` | Tests, image pushed to staging ECR, agrixpert-infra rolls it out to staging |
| Tag `api-vX.Y.Z` | GitHub Release with `openapi.yaml`, and (after approval) prod rollout |

Repository settings needed: environments `staging` and `prod`, each with variable
`AWS_DEPLOY_ROLE_ARN` (output `ApiDeployRoleArn` of the agrixpert-infra Ci stack); secret
`INFRA_DISPATCH_TOKEN` (fine-grained token with Actions: write on agrixpert-infra).

## Tests inside a container

If Testcontainers cannot reach Docker (for example when Gradle itself runs in a container), point the
tests at an empty PostgreSQL instead:

```sh
TEST_EXTERNAL_DB=true SPRING_DATASOURCE_URL=jdbc:postgresql://host:5432/db \
SPRING_DATASOURCE_USERNAME=u SPRING_DATASOURCE_PASSWORD=p ./gradlew test
```
