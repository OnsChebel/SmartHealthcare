# syntax=docker/dockerfile:1
# Construire depuis la RACINE du projet (le contexte contient les contrats partagés) :
#   docker build -f api-gateway/Dockerfile -t smart-healthcare/api-gateway .
# ---------- Étape 1 : compilation Maven (le cache ~/.m2 accélère les builds suivants)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY api-gateway/pom.xml api-gateway/pom.xml
COPY api-gateway/src api-gateway/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -f api-gateway/pom.xml -DskipTests package

# ---------- Étape 2 : image d'exécution légère (JRE seulement)
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/api-gateway/target/*.jar app.jar
EXPOSE 8888
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
