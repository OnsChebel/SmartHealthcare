package com.healthcare.telemetry.domain;

import com.healthcare.telemetry.grpc.VitalSignReading;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Validation des mesures reçues (scénario "données invalides").
 * En proto3 un champ absent vaut 0 : une fréquence cardiaque à 0 signifie donc "mesure incomplète".
 */
public final class VitalsValidator {

    private static final Pattern PATIENT_ID = Pattern.compile("P\\d{3}");

    private VitalsValidator() {
    }

    public static List<String> valider(VitalSignReading r) {
        List<String> erreurs = new ArrayList<>();
        if (!PATIENT_ID.matcher(r.getPatientId()).matches()) {
            erreurs.add("patient_id invalide (format attendu P001) : '" + r.getPatientId() + "'");
        }
        if (r.getCapteurId().isBlank()) {
            erreurs.add("capteur_id manquant");
        }
        plage(erreurs, "frequence_cardiaque", r.getFrequenceCardiaque(), 20, 250);
        plage(erreurs, "saturation_oxygene", r.getSaturationOxygene(), 50, 100);
        plage(erreurs, "tension_systolique", r.getTensionSystolique(), 50, 260);
        plage(erreurs, "frequence_respiratoire", r.getFrequenceRespiratoire(), 4, 60);
        if (r.getTemperature() < 30.0 || r.getTemperature() > 45.0) {
            erreurs.add("temperature hors plage physiologique [30-45] : " + r.getTemperature());
        }
        return erreurs;
    }

    private static void plage(List<String> erreurs, String champ, int valeur, int min, int max) {
        if (valeur == 0) {
            erreurs.add(champ + " manquant");
        } else if (valeur < min || valeur > max) {
            erreurs.add(champ + " hors plage [" + min + "-" + max + "] : " + valeur);
        }
    }
}
