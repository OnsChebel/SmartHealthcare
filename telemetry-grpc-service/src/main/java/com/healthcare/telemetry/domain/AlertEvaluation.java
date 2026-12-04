package com.healthcare.telemetry.domain;

import com.healthcare.telemetry.grpc.Priorite;
import com.healthcare.telemetry.grpc.TypeAlerte;

import java.util.List;

/** Résultat de l'analyse d'une mesure par le moteur d'alertes. */
public record AlertEvaluation(List<TypeAlerte> types, int score, Priorite priorite, String description) {

    public boolean alerteNecessaire() {
        return !types.isEmpty();
    }
}
