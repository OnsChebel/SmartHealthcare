# syntax=docker/dockerfile:1
# Construire depuis la RACINE du projet (le contexte contient les contrats partagés) :
#   docker build -f orchestrator-service/Dockerfile -t smart-healthcare/orchestrator-service .
# ---------- Étape 1 : compilation Maven (le cache ~/.m2 accélère les builds suivants)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
# Contrats des fournisseurs (XSD SOAP + .proto gRPC) utilisés pour générer les clients
COPY soap-insurance-service/src/main/resources/xsd soap-insurance-service/src/main/resources/xsd
COPY telemetry-grpc-service/src/main/proto telemetry-grpc-service/src/main/proto
COPY orchestrator-service/pom.xml orchestrator-service/pom.xml
COPY orchestrator-service/src orchestrator-service/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -f orchestrator-service/pom.xml -DskipTests package

# ---------- Étape 2 : image d'exécution légère (JRE seulement)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/orchestrator-service/target/*.jar app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
