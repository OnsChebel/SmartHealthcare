package com.healthcare.soap.domain;

/** Résultat de la vérification des droits CNAM (règle métier pure, indépendante de SOAP). */
public record ResultatDroits(
        boolean eligible,
        String statutCouverture,
        int tauxRemboursement,
        String regime,
        String message
) {
}
