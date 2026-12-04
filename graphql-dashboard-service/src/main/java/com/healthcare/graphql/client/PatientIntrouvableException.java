package com.healthcare.graphql.client;

public class PatientIntrouvableException extends RuntimeException {
    public PatientIntrouvableException(String patientId) {
        super("Patient introuvable : " + patientId);
    }
}
