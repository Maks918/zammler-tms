# Cloud image: one service gives both the SPA and the API (Render + Neon, see README).
# Local docker compose does not use it, it builds backend/Dockerfile and frontend/Dockerfile.
FROM node:22-alpine AS frontend
WORKDIR /build
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build
COPY backend/pom.xml .
COPY backend/src ./src
COPY --from=frontend /build/dist ./src/main/resources/static
# Tests need Docker (Testcontainers), so they run outside the image build: ./mvnw test
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=backend /build/target/tms-backend.jar app.jar
USER app
# For 512 MB of memory and a slow CPU; can be overridden by an environment variable
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"
ENTRYPOINT ["java", "-jar", "app.jar"]
