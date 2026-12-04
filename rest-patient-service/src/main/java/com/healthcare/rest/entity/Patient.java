package com.healthcare.rest.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Patient {

    @Id
    private String patientId;
    private String nom;
    private String prenom;
    private String telephone;
    private String email;
    private String adresse;
    private String codeVignetteCNAM;

    protected Patient() {
    }

    public Patient(String patientId, String nom, String prenom, String telephone, String email,
                   String adresse, String codeVignetteCNAM) {
        this.patientId = patientId;
        this.nom = nom;
        this.prenom = prenom;
        this.telephone = telephone;
        this.email = email;
        this.adresse = adresse;
        this.codeVignetteCNAM = codeVignetteCNAM;
    }

    public String getPatientId() { return patientId; }
    public String getNom() { return nom; }
    public String getPrenom() { return prenom; }
    public String getTelephone() { return telephone; }
    public String getEmail() { return email; }
    public String getAdresse() { return adresse; }
    public String getCodeVignetteCNAM() { return codeVignetteCNAM; }

    public void mettreAJourCoordonnees(String telephone, String email, String adresse) {
        this.telephone = telephone;
        this.email = email;
        this.adresse = adresse;
    }
}
