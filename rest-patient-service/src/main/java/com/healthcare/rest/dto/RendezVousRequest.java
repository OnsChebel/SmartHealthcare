package com.healthcare.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corps de POST /api/rest/rendez-vous. */
public record RendezVousRequest(
        @NotBlank @Pattern(regexp = "P\\d{3}", message = "format attendu : P001") String patientId,
        @NotBlank String creneauId,
        @Size(max = 200) String motif
) {
}
