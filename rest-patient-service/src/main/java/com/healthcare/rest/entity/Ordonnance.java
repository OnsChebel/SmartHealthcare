package com.healthcare.rest.entity;

import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Ordonnance {

    @Id
    private String id;
    private String patientId;
    private LocalDate dateEmission;
    private String medecinPrescripteur;
    private boolean active;

    @ElementCollection(fetch = FetchType.EAGER)
    private List<String> medicaments = new ArrayList<>();

    protected Ordonnance() {
    }

    public Ordonnance(String id, String patientId, LocalDate dateEmission, String medecinPrescripteur,
                      boolean active, List<String> medicaments) {
        this.id = id;
        this.patientId = patientId;
        this.dateEmission = dateEmission;
        this.medecinPrescripteur = medecinPrescripteur;
        this.active = active;
        this.medicaments = new ArrayList<>(medicaments);
    }

    public String getId() { return id; }
    public String getPatientId() { return patientId; }
    public LocalDate getDateEmission() { return dateEmission; }
    public String getMedecinPrescripteur() { return medecinPrescripteur; }
    public boolean isActive() { return active; }
    public List<String> getMedicaments() { return medicaments; }
}
