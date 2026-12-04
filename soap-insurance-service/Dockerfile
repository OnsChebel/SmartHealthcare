# syntax=docker/dockerfile:1
# Construire depuis la RACINE du projet (le contexte contient les contrats partagés) :
#   docker build -f soap-insurance-service/Dockerfile -t smart-healthcare/soap-insurance-service .
# ---------- Étape 1 : compilation Maven (le cache ~/.m2 accélère les builds suivants)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY soap-insurance-service/pom.xml soap-insurance-service/pom.xml
COPY soap-insurance-service/src soap-insurance-service/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -f soap-insurance-service/pom.xml -DskipTests package

# ---------- Étape 2 : image d'exécution légère (JRE seulement)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/soap-insurance-service/target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
