package com.healthcare.rest.dto;

import com.healthcare.rest.entity.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Objets JSON renvoyés par l'API (on n'expose pas directement les entités JPA). */
public final class Dtos {

    private Dtos() {
    }

    public record PatientDto(String patientId, String nom, String prenom, String telephone, String email,
                             String adresse, String codeVignetteCNAM) {
        public static PatientDto from(Patient p) {
            return new PatientDto(p.getPatientId(), p.getNom(), p.getPrenom(), p.getTelephone(), p.getEmail(),
                    p.getAdresse(), p.getCodeVignetteCNAM());
        }
    }

    public record CreneauDto(String id, String medecin, String specialite, LocalDateTime dateHeure, boolean disponible) {
        public static CreneauDto from(Creneau c) {
            return new CreneauDto(c.getId(), c.getMedecin(), c.getSpecialite(), c.getDateHeure(), c.isDisponible());
        }
    }

    public record RendezVousDto(String id, String patientId, String creneauId, String medecin, String specialite,
                                LocalDateTime dateHeure, String motif, boolean estUrgence, StatutRendezVous statut,
                                LocalDateTime dateCreation) {
        public static RendezVousDto from(RendezVous r) {
            return new RendezVousDto(r.getId(), r.getPatientId(), r.getCreneauId(), r.getMedecin(), r.getSpecialite(),
                    r.getDateHeure(), r.getMotif(), r.isEstUrgence(), r.getStatut(), r.getDateCreation());
        }
    }

    public record OrdonnanceDto(String id, String patientId, LocalDate dateEmission, String medecinPrescripteur,
                                boolean active, List<String> medicaments) {
        public static OrdonnanceDto from(Ordonnance o) {
            return new OrdonnanceDto(o.getId(), o.getPatientId(), o.getDateEmission(), o.getMedecinPrescripteur(),
                    o.isActive(), List.copyOf(o.getMedicaments()));
        }
    }

    public record InterventionDto(String id, String patientId, String alerteId, String type, String priorite,
                                  String motif, String statut, String rendezVousId, LocalDateTime dateCreation,
                                  boolean reutilisee) {
        public static InterventionDto from(Intervention i) {
            return from(i, false);
        }

        /** reutilisee = true : intervention déjà ouverte, la nouvelle alerte lui a été rattachée. */
        public static InterventionDto from(Intervention i, boolean reutilisee) {
            return new InterventionDto(i.getId(), i.getPatientId(), i.getAlerteId(), i.getType(), i.getPriorite(),
                    i.getMotif(), i.getStatut(), i.getRendezVousId(), i.getDateCreation(), reutilisee);
        }
    }
}
