package com.healthcare.rest.config;

import com.healthcare.rest.exception.AccesRefuseException;

/**
 * Contrôle d'accès "propriétaire" (protection contre l'IDOR).
 * La gateway authentifie le JWT puis transmet l'identité dans X-User-Id / X-User-Role.
 * Un PATIENT ne peut accéder qu'à SES données ; MEDECIN, ADMIN et SERVICE (orchestrateur) accèdent à tout.
 * Sans en-tête (appel interne au réseau Docker ou test), l'accès est accordé.
 */
public final class AccessGuard {

    private AccessGuard() {
    }

    public static void verifierProprietaire(String patientId, String userRole, String userId) {
        if ("PATIENT".equals(userRole) && !patientId.equals(userId)) {
            throw new AccesRefuseException("Un patient ne peut consulter que son propre dossier");
        }
    }
}
