# Stage 1: Build stage
FROM maven:3.10.2-eclipse-temurin-27-alpine AS builder
WORKDIR /build

# Cache dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B || true

# Build executable jar
COPY src ./src
RUN mvn clean package -DskipTests -B

# Stage 2: Slim JRE runtime stage (Java 21 LTS matching pom.xml)
FROM eclipse-temurin:21-jre-alpine AS runner
WORKDIR /app

# Install curl for healthcheck and configure non-root user
RUN apk add --no-cache curl && \
    addgroup -S appgroup && \
    adduser -S appuser -G appgroup

# Copy only the application jar from the builder stage with non-root ownership
COPY --from=builder --chown=appuser:appgroup /build/target/*.jar app.jar

# Switch to non-root user
USER appuser:appgroup

EXPOSE 8080

# Healthcheck targeting Actuator health endpoint
HEALTHCHECK --interval=30s --timeout=3s --start-period=30s --retries=3 \
  CMD curl -f http://localhost:8080/actuator/health || exit 1

# Container-friendly JVM memory flags
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
