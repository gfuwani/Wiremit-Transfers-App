# Stage 1: Build the Kotlin Ktor application
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /app

COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN chmod +x gradlew

# Warm dependency cache for faster incremental builds
RUN ./gradlew dependencies --no-daemon

COPY src ./src
RUN ./gradlew installDist --no-daemon

# Stage 2: Minimal runtime image
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S wiremit && adduser -S wiremit -G wiremit
COPY --from=builder /app/build/install/wiremit-transfers-backend /app/
USER wiremit

EXPOSE 8080
ENTRYPOINT ["/app/bin/wiremit-transfers-backend"]
