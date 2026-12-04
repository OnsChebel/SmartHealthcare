package com.healthcare.telemetry.web;

import com.google.protobuf.Timestamp;
import com.healthcare.telemetry.grpc.VitalSignReading;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

/** Génère des mesures simulées selon un scénario (NORMAL, CRITIQUE, CHUTE, INVALIDE). */
public final class ReadingFactory {

    private ReadingFactory() {
    }

    public static VitalSignReading mesure(String patientId, String scenario, int index) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        VitalSignReading.Builder b = VitalSignReading.newBuilder()
                .setPatientId(patientId)
                .setCapteurId("CARDIO-" + patientId)
                .setHorodatage(maintenant());
        switch (scenario) {
            case "CRITIQUE" -> b.setFrequenceCardiaque(135 + rnd.nextInt(25)).setSaturationOxygene(84 + rnd.nextInt(4))
                    .setTemperature(38.4).setTensionSystolique(88 + rnd.nextInt(6)).setFrequenceRespiratoire(27);
            case "CHUTE" -> b.setFrequenceCardiaque(105).setSaturationOxygene(94).setTemperature(36.9)
                    .setTensionSystolique(112).setFrequenceRespiratoire(19).setChuteDetectee(true);
            case "INVALIDE" -> {
                // une mesure sur deux est incomplète, l'autre a un identifiant patient invalide
                if (index % 2 == 0) {
                    b.setSaturationOxygene(97).setTemperature(36.8); // FC, tension et FR manquantes
                } else {
                    b.setPatientId("PATIENT-X").setFrequenceCardiaque(400).setSaturationOxygene(97)
                            .setTemperature(36.8).setTensionSystolique(120).setFrequenceRespiratoire(16);
                }
            }
            default -> b.setFrequenceCardiaque(68 + rnd.nextInt(15)).setSaturationOxygene(96 + rnd.nextInt(4))
                    .setTemperature(36.5 + rnd.nextInt(6) / 10.0).setTensionSystolique(115 + rnd.nextInt(15))
                    .setFrequenceRespiratoire(14 + rnd.nextInt(4));
        }
        return b.build();
    }

    private static Timestamp maintenant() {
        Instant now = Instant.now();
        return Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()).build();
    }
}
