# syntax=docker/dockerfile:1
# Construire depuis la RACINE du projet (le contexte contient les contrats partagés) :
#   docker build -f telemetry-grpc-service/Dockerfile -t smart-healthcare/telemetry-grpc-service .
# ---------- Étape 1 : compilation Maven (le cache ~/.m2 accélère les builds suivants)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY telemetry-grpc-service/pom.xml telemetry-grpc-service/pom.xml
COPY telemetry-grpc-service/src telemetry-grpc-service/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -f telemetry-grpc-service/pom.xml -DskipTests package

# ---------- Étape 2 : image d'exécution légère (JRE seulement)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/telemetry-grpc-service/target/*.jar app.jar
EXPOSE 8085 9090
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
