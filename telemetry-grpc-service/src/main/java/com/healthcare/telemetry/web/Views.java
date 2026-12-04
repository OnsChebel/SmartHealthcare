package com.healthcare.telemetry.web;

import com.google.protobuf.Timestamp;
import com.healthcare.telemetry.grpc.MedicalAlert;
import com.healthcare.telemetry.grpc.TypeAlerte;
import com.healthcare.telemetry.grpc.VitalSignReading;

import java.time.Instant;
import java.util.List;

/** Représentations JSON des messages Protobuf pour l'API HTTP de consultation. */
public final class Views {

    private Views() {
    }

    public record ConstantesView(String patientId, String capteurId, int frequenceCardiaque, int saturationOxygene,
                                 double temperature, int tensionSystolique, int frequenceRespiratoire,
                                 boolean chuteDetectee, Instant horodatage) {
        public static ConstantesView from(VitalSignReading r) {
            return new ConstantesView(r.getPatientId(), r.getCapteurId(), r.getFrequenceCardiaque(),
                    r.getSaturationOxygene(), r.getTemperature(), r.getTensionSystolique(),
                    r.getFrequenceRespiratoire(), r.getChuteDetectee(), instant(r.getHorodatage()));
        }
    }

    public record AlerteView(String alerteId, String patientId, List<String> types, String priorite, int scoreRisque,
                             String description, ConstantesView mesure, Instant horodatage) {
        public static AlerteView from(MedicalAlert a) {
            return new AlerteView(a.getAlerteId(), a.getPatientId(),
                    a.getTypesList().stream().map(TypeAlerte::name).toList(), a.getPriorite().name(),
                    a.getScoreRisque(), a.getDescription(), ConstantesView.from(a.getMesure()),
                    instant(a.getHorodatage()));
        }
    }

    public record SimulationRequest(String patientId, String scenario, Integer nombre) {
    }

    public record SimulationResult(String patientId, String scenario, int mesuresEnvoyees, int mesuresValides,
                                   int mesuresRejetees, List<AlerteView> alertes, List<String> erreurs) {
    }

    static Instant instant(Timestamp t) {
        return Instant.ofEpochSecond(t.getSeconds(), t.getNanos());
    }
}
