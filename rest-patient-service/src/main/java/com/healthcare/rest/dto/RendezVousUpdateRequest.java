package com.healthcare.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de PUT /api/rest/rendez-vous/{id} : déplacer un rendez-vous vers un autre créneau. */
public record RendezVousUpdateRequest(
        @NotBlank String creneauId,
        @Size(max = 200) String motif
) {
}
