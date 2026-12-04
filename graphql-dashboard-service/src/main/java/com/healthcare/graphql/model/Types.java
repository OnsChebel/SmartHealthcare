package com.healthcare.graphql.model;

import java.util.List;

/**
 * Types Java correspondant au schéma GraphQL (schema.graphqls).
 * Spring for GraphQL associe automatiquement les champs par leur NOM (comme les records du TP Book/Author).
 */
public final class Types {

    private Types() {
    }

    public enum NiveauRisque { FAIBLE, MODERE, ELEVE, CRITIQUE }

    public enum Priorite { BASSE, MOYENNE, HAUTE, CRITIQUE }

    public enum StatutAdministratif { COUVERT, NON_COUVERT, INCONNU }

    public enum StatutPriseEnCharge { AMBULANCE_ENVOYEE, CONSULTATION_PLANIFIEE, A_DECLENCHER_MANUELLEMENT }

    /** Partie "locale" du dossier ; les autres champs sont résolus à la demande par @SchemaMapping. */
    public record PatientDossier(String patientId, String serviceHospitalier, String pathologie,
                                 NiveauRisque niveauRisque, String medecinReferent) {
        public PatientDossier avecNiveau(NiveauRisque nouveau) {
            return new PatientDossier(patientId, serviceHospitalier, pathologie, nouveau, medecinReferent);
        }
    }

    public record ConstantesVitales(int frequenceCardiaque, int saturationOxygene, double temperature,
                                    int tensionSystolique, int frequenceRespiratoire, boolean chuteDetectee,
                                    String horodatage) {
    }

    public record AlerteMedicale(String id, List<String> types, Priorite priorite, int scoreRisque,
                                 String description, String horodatage) {
    }

    public record Couverture(StatutAdministratif statut, String regime, String codeVignetteCNAM,
                             String dateFinValidite, String groupeSanguin, List<String> allergies) {
    }

    public record ActeSoin(String id, String date, String description, String lettreCleActe, double montant,
                           double partRemboursee) {
    }

    public record FicheInterventionUrgence(String id, String patientId, String alerteId, String typeAlerte,
                                           Priorite priorite, Integer scoreRisque,
                                           StatutAdministratif statutAdministratif, Integer tauxRemboursement,
                                           String interventionId, String rendezVousUrgenceId,
                                           StatutPriseEnCharge statutPriseEnCharge, String workflowId,
                                           String horodatage) {
    }

    public record InterventionUrgenceInput(String patientId, String alerteId, String typeAlerte, Priorite priorite,
                                           Integer scoreRisque, StatutAdministratif statutAdministratif,
                                           Integer tauxRemboursement, String interventionId,
                                           String rendezVousUrgenceId, StatutPriseEnCharge statutPriseEnCharge,
                                           String workflowId) {
    }

    public record CompteurNiveau(NiveauRisque niveau, int nombre) {
    }

    public record Indicateurs(int patientsSuivis, List<CompteurNiveau> patientsParNiveauRisque,
                              int interventionsTotal, int interventionsAmbulance, int interventionsNonCouvertes) {
    }
}
