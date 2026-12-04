package com.healthcare.telemetry;

import com.healthcare.telemetry.domain.AlertEngine;
import com.healthcare.telemetry.domain.AlertEvaluation;
import com.healthcare.telemetry.domain.VitalsValidator;
import com.healthcare.telemetry.grpc.Priorite;
import com.healthcare.telemetry.grpc.TypeAlerte;
import com.healthcare.telemetry.grpc.VitalSignReading;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Tests unitaires : détection de seuils, score de risque, priorisation, validation. */
class AlertEngineTest {

    private static VitalSignReading.Builder normale() {
        return VitalSignReading.newBuilder().setPatientId("P001").setCapteurId("CARDIO-P001")
                .setFrequenceCardiaque(72).setSaturationOxygene(98).setTemperature(36.8)
                .setTensionSystolique(120).setFrequenceRespiratoire(16);
    }

    @Test
    void mesureNormaleNeDeclencheAucuneAlerte() {
        AlertEvaluation e = AlertEngine.evaluer(normale().build());
        assertFalse(e.alerteNecessaire());
        assertEquals(0, e.score());
    }

    @Test
    void detresseCardioRespiratoireEstCritique() {
        AlertEvaluation e = AlertEngine.evaluer(normale().setFrequenceCardiaque(145).setSaturationOxygene(86)
                .setTensionSystolique(88).setFrequenceRespiratoire(28).build());
        assertTrue(e.types().containsAll(java.util.List.of(TypeAlerte.TACHYCARDIE, TypeAlerte.DESATURATION,
                TypeAlerte.HYPOTENSION, TypeAlerte.DETRESSE_RESPIRATOIRE)));
        assertEquals(Priorite.CRITIQUE, e.priorite());
        assertTrue(e.score() >= 7);
    }

    @Test
    void fievreAvecPolypneeModereeEstMoyenne() {
        AlertEvaluation e = AlertEngine.evaluer(normale().setTemperature(39.5).setFrequenceRespiratoire(22).build());
        assertEquals(java.util.List.of(TypeAlerte.HYPERTHERMIE), e.types());
        assertEquals(4, e.score());
        assertEquals(Priorite.MOYENNE, e.priorite());
    }

    @Test
    void chuteEstToujoursCritique() {
        AlertEvaluation e = AlertEngine.evaluer(normale().setChuteDetectee(true).build());
        assertTrue(e.types().contains(TypeAlerte.CHUTE));
        assertEquals(Priorite.CRITIQUE, e.priorite());
    }

    @Test
    void mesureIncompleteOuInvalideEstRejetee() {
        VitalSignReading incomplete = VitalSignReading.newBuilder().setPatientId("P001").setCapteurId("C")
                .setSaturationOxygene(97).setTemperature(36.8).build();
        assertFalse(VitalsValidator.valider(incomplete).isEmpty());

        VitalSignReading mauvaisId = normale().setPatientId("PATIENT-X").build();
        assertTrue(VitalsValidator.valider(mauvaisId).get(0).contains("patient_id"));

        assertTrue(VitalsValidator.valider(normale().build()).isEmpty());
    }
}
