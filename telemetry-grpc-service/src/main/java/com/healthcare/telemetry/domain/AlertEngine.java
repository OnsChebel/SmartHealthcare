package com.healthcare.telemetry.domain;

import com.healthcare.telemetry.grpc.Priorite;
import com.healthcare.telemetry.grpc.TypeAlerte;
import com.healthcare.telemetry.grpc.VitalSignReading;

import java.util.ArrayList;
import java.util.List;

/**
 * Moteur de détection et de PRIORISATION des alertes (valeur ajoutée n°1).
 *
 * 1) Détection : chaque constante est comparée à un seuil critique -> type(s) d'alerte.
 * 2) Score de risque 0..18 inspiré du score NEWS2 (simplifié, PEDAGOGIQUE, non validé médicalement) :
 *    chaque constante rapporte 0 à 3 points selon son écart à la normale, +3 en cas de chute.
 * 3) Priorité : CRITIQUE (score >= 7 ou signe vital extrême), HAUTE (5-6), MOYENNE (3-4), BASSE (0-2).
 * Une mesure normale ne génère AUCUNE alerte (pas de fausse alerte).
 */
public final class AlertEngine {

    private AlertEngine() {
    }

    public static AlertEvaluation evaluer(VitalSignReading r) {
        List<TypeAlerte> types = new ArrayList<>();
        int fc = r.getFrequenceCardiaque();
        int spo2 = r.getSaturationOxygene();
        double temp = r.getTemperature();
        int sys = r.getTensionSystolique();
        int fr = r.getFrequenceRespiratoire();

        if (fc > 120) types.add(TypeAlerte.TACHYCARDIE);
        if (fc < 45) types.add(TypeAlerte.BRADYCARDIE);
        if (spo2 < 90) types.add(TypeAlerte.DESATURATION);
        if (temp >= 39.0) types.add(TypeAlerte.HYPERTHERMIE);
        if (sys < 90) types.add(TypeAlerte.HYPOTENSION);
        if (sys >= 180) types.add(TypeAlerte.HYPERTENSION);
        if (fr >= 25) types.add(TypeAlerte.DETRESSE_RESPIRATOIRE);
        if (r.getChuteDetectee()) types.add(TypeAlerte.CHUTE);

        int score = pointsFc(fc) + pointsSpo2(spo2) + pointsTemp(temp) + pointsSys(sys) + pointsFr(fr)
                + (r.getChuteDetectee() ? 3 : 0);

        boolean extreme = spo2 < 85 || fc >= 150 || fc <= 35 || sys < 80 || r.getChuteDetectee();
        Priorite priorite;
        if (score >= 7 || (extreme && !types.isEmpty())) {
            priorite = Priorite.CRITIQUE;
        } else if (score >= 5) {
            priorite = Priorite.HAUTE;
        } else if (score >= 3) {
            priorite = Priorite.MOYENNE;
        } else {
            priorite = Priorite.BASSE;
        }

        String description = types.isEmpty()
                ? "Constantes dans les normes"
                : String.format("%s - FC %d bpm, SpO2 %d%%, T %.1f°C, PAS %d mmHg, FR %d/min (score %d)",
                types, fc, spo2, temp, sys, fr, score);
        return new AlertEvaluation(List.copyOf(types), score, priorite, description);
    }

    static int pointsFc(int fc) {
        if (fc <= 40 || fc >= 131) return 3;
        if (fc >= 111) return 2;
        if (fc <= 50 || fc >= 91) return 1;
        return 0;
    }

    static int pointsSpo2(int spo2) {
        if (spo2 <= 91) return 3;
        if (spo2 <= 93) return 2;
        if (spo2 <= 95) return 1;
        return 0;
    }

    static int pointsTemp(double t) {
        if (t <= 35.0) return 3;
        if (t >= 39.1) return 2;
        if (t <= 36.0 || t >= 38.1) return 1;
        return 0;
    }

    static int pointsSys(int sys) {
        if (sys <= 90 || sys >= 220) return 3;
        if (sys <= 100) return 2;
        if (sys <= 110) return 1;
        return 0;
    }

    static int pointsFr(int fr) {
        if (fr <= 8 || fr >= 25) return 3;
        if (fr >= 21) return 2;
        if (fr <= 11) return 1;
        return 0;
    }
}
