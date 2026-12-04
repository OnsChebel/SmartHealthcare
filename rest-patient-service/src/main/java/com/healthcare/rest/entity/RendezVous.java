package com.healthcare.rest.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

import java.time.LocalDateTime;

@Entity
public class RendezVous {

    @Id
    private String id;
    private String patientId;
    private String creneauId;
    private String medecin;
    private String specialite;
    private LocalDateTime dateHeure;
    private String motif;
    private boolean estUrgence;
    @Enumerated(EnumType.STRING)
    private StatutRendezVous statut;
    private LocalDateTime dateCreation;

    protected RendezVous() {
    }

    public RendezVous(String id, String patientId, String creneauId, String medecin, String specialite,
                      LocalDateTime dateHeure, String motif, boolean estUrgence, StatutRendezVous statut) {
        this.id = id;
        this.patientId = patientId;
        this.creneauId = creneauId;
        this.medecin = medecin;
        this.specialite = specialite;
        this.dateHeure = dateHeure;
        this.motif = motif;
        this.estUrgence = estUrgence;
        this.statut = statut;
        this.dateCreation = LocalDateTime.now();
    }

    public String getId() { return id; }
    public String getPatientId() { return patientId; }
    public String getCreneauId() { return creneauId; }
    public String getMedecin() { return medecin; }
    public String getSpecialite() { return specialite; }
    public LocalDateTime getDateHeure() { return dateHeure; }
    public String getMotif() { return motif; }
    public boolean isEstUrgence() { return estUrgence; }
    public StatutRendezVous getStatut() { return statut; }
    public LocalDateTime getDateCreation() { return dateCreation; }

    public void deplacer(Creneau nouveau, String nouveauMotif) {
        this.creneauId = nouveau.getId();
        this.medecin = nouveau.getMedecin();
        this.specialite = nouveau.getSpecialite();
        this.dateHeure = nouveau.getDateHeure();
        if (nouveauMotif != null && !nouveauMotif.isBlank()) {
            this.motif = nouveauMotif;
        }
        this.statut = StatutRendezVous.MODIFIE;
    }

    public void annuler() {
        this.statut = StatutRendezVous.ANNULE;
    }
}
