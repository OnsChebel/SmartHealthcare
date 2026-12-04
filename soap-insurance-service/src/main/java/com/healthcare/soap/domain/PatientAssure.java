package com.healthcare.soap.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * Dossier patient "institutionnel" tel que le connaît le système legacy CNAM / hôpital.
 * Données entièrement fictives.
 */
public record PatientAssure(
        String patientId,
        String nom,
        String prenom,
        LocalDate dateNaissance,
        String groupeSanguin,
        List<String> allergies,
        List<String> antecedents,
        String codeVignetteCNAM,
        String regime,
        LocalDate dateFinValidite
) {
}
