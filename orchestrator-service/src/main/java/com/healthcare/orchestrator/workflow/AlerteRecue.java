package com.healthcare.orchestrator.workflow;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Alerte à traiter par le workflow (reçue via gRPC, ou déclarée manuellement via HTTP). */
public record AlerteRecue(String alerteId, String patientId, List<String> types, String priorite, int scoreRisque,
                          String description, String source, Instant recueA) {

    private static final Map<String, Integer> RANG = Map.of("CRITIQUE", 4, "HAUTE", 3, "MOYENNE", 2, "BASSE", 1);

    /** Rang de priorité utilisé par la file de traitement (plus grand = traité en premier). */
    public int rang() {
        return RANG.getOrDefault(priorite, 0);
    }

    public String typePrincipal() {
        return types.isEmpty() ? "INCONNU" : types.get(0);
    }
}
