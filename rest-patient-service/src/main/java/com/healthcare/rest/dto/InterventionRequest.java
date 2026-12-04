package com.healthcare.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/rest/interventions (appelé par l'orchestrateur). */
public record InterventionRequest(
        @NotBlank @Pattern(regexp = "P\\d{3}", message = "format attendu : P001") String patientId,
        @NotBlank @Pattern(regexp = "CRITIQUE|HAUTE|MOYENNE|BASSE") String priorite,
        @NotBlank @Size(max = 300) String motif,
        String alerteId
) {
}
