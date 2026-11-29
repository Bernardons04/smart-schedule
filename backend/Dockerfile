# Multi-stage Dockerfile for SmartSchedule Backend (Java 21 + Spring Boot)

# Stage 1: Build using official Maven with Eclipse Temurin 21
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

# Cache Maven dependencies by copying pom.xml first
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code and build production JAR (skipping tests to avoid DB access during container build)
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Runtime image using Eclipse Temurin JRE 21
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Run as non-root user for security best practices
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser:appgroup

# Copy solely the built application JAR from builder stage
COPY --from=builder /build/target/backend-0.0.1-SNAPSHOT.jar app.jar

# Document default exposed port
EXPOSE 8080

# Execute Spring Boot application
# server.port will pick up ${PORT:8080} defined in application.yaml or override directly
ENTRYPOINT ["java", "-jar", "app.jar"]
