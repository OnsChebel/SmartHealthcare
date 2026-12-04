package com.healthcare.rest.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
public class Creneau {

    @Id
    private String id;
    private String medecin;
    private String specialite;
    private LocalDateTime dateHeure;
    private boolean disponible;

    /** Verrou optimiste : empêche deux réservations simultanées du même créneau. */
    @Version
    private Long version;

    protected Creneau() {
    }

    public Creneau(String id, String medecin, String specialite, LocalDateTime dateHeure) {
        this.id = id;
        this.medecin = medecin;
        this.specialite = specialite;
        this.dateHeure = dateHeure;
        this.disponible = true;
    }

    public String getId() { return id; }
    public String getMedecin() { return medecin; }
    public String getSpecialite() { return specialite; }
    public LocalDateTime getDateHeure() { return dateHeure; }
    public boolean isDisponible() { return disponible; }
    public Long getVersion() { return version; }

    public void reserver() { this.disponible = false; }
    public void liberer() { this.disponible = true; }
}
