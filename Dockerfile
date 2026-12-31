# Single image: the frontend build is bundled into the Spring Boot jar (same origin: session cookie, CSRF and WebSocket need no proxy/CORS).
FROM node:26-slim AS frontend
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ ./
# baked into the bundle by vite.config.ts (no git inside the image); CI passes the release version
ARG APP_VERSION=dev
ENV APP_VERSION=$APP_VERSION
RUN npm run build

FROM maven:3-eclipse-temurin-27 AS builder
WORKDIR /app
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /app/dist ./src/main/resources/static
# tests need a PostgreSQL (lupus_test): they run in the CI `test` job, not in the image build
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:25-jre-alpine AS production
WORKDIR /app
COPY --from=builder /app/target/lupus-*.jar app.jar
EXPOSE 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
