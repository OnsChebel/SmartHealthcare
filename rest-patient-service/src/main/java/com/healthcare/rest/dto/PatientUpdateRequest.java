package com.healthcare.rest.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Corps de PUT /api/rest/patients/{id} : mise à jour des coordonnées. */
public record PatientUpdateRequest(
        @NotBlank @Pattern(regexp = "\\+?[0-9 ]{8,20}", message = "numéro de téléphone invalide") String telephone,
        @Email String email,
        @NotBlank @Size(max = 200) String adresse
) {
}
