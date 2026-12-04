# syntax=docker/dockerfile:1
# Construire depuis la RACINE du projet (le contexte contient les contrats partagés) :
#   docker build -f rest-patient-service/Dockerfile -t smart-healthcare/rest-patient-service .
# ---------- Étape 1 : compilation Maven (le cache ~/.m2 accélère les builds suivants)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY rest-patient-service/pom.xml rest-patient-service/pom.xml
COPY rest-patient-service/src rest-patient-service/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -f rest-patient-service/pom.xml -DskipTests package

# ---------- Étape 2 : image d'exécution légère (JRE seulement)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/rest-patient-service/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
