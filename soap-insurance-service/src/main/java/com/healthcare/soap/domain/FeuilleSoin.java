package com.healthcare.soap.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Feuille de soins enregistrée (certifiée ou non prise en charge). */
public record FeuilleSoin(
        String numeroFeuille,
        String patientId,
        String lettreCleActe,
        BigDecimal montant,
        BigDecimal partRemboursee,
        int tauxApplique,
        String statutValidation,
        LocalDate dateActe
) {
}
