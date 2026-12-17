# syntax=docker/dockerfile:1
# Image backend house-moving-service (Spring Boot, Java 21).
#
# Build (trong thư mục backend):  docker build -t house-moving-backend:local .
# Thường chạy qua docker compose:  docker compose up -d --build backend
#
# Hai giai đoạn: giai đoạn 1 build file jar bằng Maven, giai đoạn 2 chỉ chứa JRE + jar
# để image chạy nhỏ gọn. Không cần cài JDK/Maven trên máy để build image.

# ---------- Giai đoạn 1: build ----------
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Copy pom trước để Docker cache lớp tải thư viện; chỉ tải lại khi pom.xml đổi.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
# Test chạy riêng (cần PostgreSQL), không chạy khi build image.
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests \
 && cp target/house-moving-service-*.jar /workspace/app.jar

# ---------- Giai đoạn 2: chạy ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Chạy bằng user thường, không dùng root
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /workspace/app.jar /app/app.jar
USER app

ENV SERVER_PORT=8080
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
