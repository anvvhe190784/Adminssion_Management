# ==============================================================================
# Parameterized multi-stage non-root Dockerfile for all 9 Spring Boot services
# Usage: docker build --build-arg SERVICE_NAME=applicant-service -t <tag> .
# ==============================================================================

FROM eclipse-temurin:21-jdk-alpine AS builder
ARG SERVICE_NAME
WORKDIR /workspace

# Copy Gradle wrapper and root project descriptors first for layer caching
COPY gradlew gradlew.bat settings.gradle build.gradle ./
COPY gradle ./gradle
COPY common-lib ./common-lib
COPY ${SERVICE_NAME} ./${SERVICE_NAME}

RUN chmod +x gradlew && \
    ./gradlew :${SERVICE_NAME}:bootJar -x test --no-daemon

FROM eclipse-temurin:21-jre-alpine AS runtime
ARG SERVICE_NAME

RUN apk add --no-cache curl && \
    addgroup -g 1001 -S appgroup && \
    adduser -u 1001 -S appuser -G appgroup

WORKDIR /app
COPY --from=builder --chown=appuser:appgroup /workspace/${SERVICE_NAME}/build/libs/*.jar /app/app.jar

USER appuser

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
