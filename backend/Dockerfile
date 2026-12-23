# syntax=docker/dockerfile:1

# Stage 1: Build and test with Maven on Java 21
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src src
RUN ./mvnw -B clean verify && cp target/task-management-api-*.jar /app/app.jar

# Stage 2: Lightweight Java 21 runtime (supports Apple Silicon arm64 and Render amd64)
FROM eclipse-temurin:21-jre-alpine AS runtime

WORKDIR /app

RUN addgroup -S app && adduser -S app -G app

COPY --from=build /app/app.jar app.jar
RUN chown app:app app.jar

USER app

ENV SPRING_PROFILES_ACTIVE=prod
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD wget -q -O /dev/null "http://127.0.0.1:${PORT:-8080}/health" || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
