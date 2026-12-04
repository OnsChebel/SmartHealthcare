package com.healthcare.rest.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.time.LocalDateTime;

/** Intervention d'urgence déclenchée par l'orchestrateur (ambulance SMUR ou consultation d'urgence). */
@Entity
public class Intervention {

    @Id
    private String id;
    private String patientId;
    private String alerteId;
    private String type;        // AMBULANCE | CONSULTATION_URGENCE
    private String priorite;    // CRITIQUE | HAUTE | MOYENNE | BASSE
    private String motif;
    private String statut;      // AMBULANCE_ENVOYEE | CONSULTATION_PLANIFIEE
    private String rendezVousId;
    private LocalDateTime dateCreation;

    protected Intervention() {
    }

    public Intervention(String id, String patientId, String alerteId, String type, String priorite,
                        String motif, String statut, String rendezVousId) {
        this.id = id;
        this.patientId = patientId;
        this.alerteId = alerteId;
        this.type = type;
        this.priorite = priorite;
        this.motif = motif;
        this.statut = statut;
        this.rendezVousId = rendezVousId;
        this.dateCreation = LocalDateTime.now();
    }

    public String getId() { return id; }
    public String getPatientId() { return patientId; }
    public String getAlerteId() { return alerteId; }
    public String getType() { return type; }
    public String getPriorite() { return priorite; }
    public String getMotif() { return motif; }
    public String getStatut() { return statut; }
    public String getRendezVousId() { return rendezVousId; }
    public LocalDateTime getDateCreation() { return dateCreation; }
}
