# Local development image: build and run the API without installing JDK 21.
#   docker compose --profile api up -d --build
# CI and AWS use Jib instead (./gradlew jib), which needs no Dockerfile.
# The JAR is platform-independent: compile natively even when targeting another CPU (e.g. arm64).
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
# Download dependencies in their own layer so code changes rebuild quickly.
RUN --mount=type=cache,target=/root/.gradle sh ./gradlew --no-daemon -q dependencies > /dev/null
COPY src src
RUN --mount=type=cache,target=/root/.gradle sh ./gradlew --no-daemon -q bootJar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
EXPOSE 8080
USER 1000:1000
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
