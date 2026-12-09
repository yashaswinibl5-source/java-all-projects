# Stage 1: Build the executable Spring Boot JAR
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /app
COPY gradlew .
COPY gradle gradle
COPY build.gradle* settings.gradle* ./
COPY src src
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon && rm -f build/libs/*-plain.jar

# Stage 2: Lightweight Java 17 runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=builder /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]