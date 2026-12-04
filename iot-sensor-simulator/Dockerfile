# syntax=docker/dockerfile:1
# Capteur IoT virtuel (lancé à la demande) :
#   docker compose run --rm iot-sensor --patient P001 --scenario CRITIQUE --nombre 5
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY telemetry-grpc-service/src/main/proto telemetry-grpc-service/src/main/proto
COPY iot-sensor-simulator/pom.xml iot-sensor-simulator/pom.xml
COPY iot-sensor-simulator/src iot-sensor-simulator/src
RUN --mount=type=cache,target=/root/.m2 mvn -q -f iot-sensor-simulator/pom.xml package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/iot-sensor-simulator/target/iot-sensor-simulator.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
