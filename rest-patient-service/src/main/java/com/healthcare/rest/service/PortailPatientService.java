package com.healthcare.rest.service;

import com.healthcare.rest.dto.InterventionRequest;
import com.healthcare.rest.dto.PatientUpdateRequest;
import com.healthcare.rest.dto.RendezVousRequest;
import com.healthcare.rest.dto.RendezVousUpdateRequest;
import com.healthcare.rest.entity.*;
import com.healthcare.rest.exception.ConflitException;
import com.healthcare.rest.exception.RessourceIntrouvableException;
import com.healthcare.rest.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Couche métier du portail patient. Les méthodes d'écriture sont transactionnelles :
 * réserver un créneau + créer le rendez-vous se fait de façon ATOMIQUE (tout ou rien).
 */
@Service
public class PortailPatientService {

    private static final Logger log = LoggerFactory.getLogger(PortailPatientService.class);

    /** Pendant cette durée, une intervention AMBULANCE déjà ouverte pour un patient est réutilisée (pas de 2e ambulance). */
    private static final Duration FENETRE_REUTILISATION = Duration.ofMinutes(10);

    /** Résultat du déclenchement : l'intervention et un indicateur « déjà ouverte » (aggravation rattachée). */
    public record ResultatIntervention(Intervention intervention, boolean reutilisee) {
    }

    private final PatientRepository patients;
    private final CreneauRepository creneaux;
    private final RendezVousRepository rendezVous;
    private final OrdonnanceRepository ordonnances;
    private final InterventionRepository interventions;

    public PortailPatientService(PatientRepository patients, CreneauRepository creneaux,
                                 RendezVousRepository rendezVous, OrdonnanceRepository ordonnances,
                                 InterventionRepository interventions) {
        this.patients = patients;
        this.creneaux = creneaux;
        this.rendezVous = rendezVous;
        this.ordonnances = ordonnances;
        this.interventions = interventions;
    }

    // ----------------------------------------------------------------- patients

    @Transactional(readOnly = true)
    public List<Patient> listerPatients() {
        return patients.findAll();
    }

    @Transactional(readOnly = true)
    public Patient patient(String patientId) {
        return patients.findById(patientId)
                .orElseThrow(() -> new RessourceIntrouvableException("Patient introuvable : " + patientId));
    }

    @Transactional
    public Patient mettreAJourCoordonnees(String patientId, PatientUpdateRequest req) {
        Patient p = patient(patientId);
        p.mettreAJourCoordonnees(req.telephone(), req.email(), req.adresse());
        return p;
    }

    @Transactional(readOnly = true)
    public List<Ordonnance> ordonnances(String patientId) {
        patient(patientId);
        return ordonnances.findByPatientIdOrderByDateEmissionDesc(patientId);
    }

    // ----------------------------------------------------------------- créneaux / rendez-vous

    @Transactional(readOnly = true)
    public List<Creneau> creneauxDisponibles(String specialite) {
        return (specialite == null || specialite.isBlank())
                ? creneaux.findByDisponibleTrueOrderByDateHeureAsc()
                : creneaux.findByDisponibleTrueAndSpecialiteIgnoreCaseOrderByDateHeureAsc(specialite);
    }

    @Transactional(readOnly = true)
    public List<RendezVous> rendezVousDuPatient(String patientId) {
        patient(patientId);
        return rendezVous.findByPatientIdOrderByDateHeureAsc(patientId);
    }

    @Transactional(readOnly = true)
    public RendezVous rendezVous(String id) {
        return rendezVous.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Rendez-vous introuvable : " + id));
    }

    @Transactional
    public RendezVous reserver(RendezVousRequest req) {
        patient(req.patientId());
        Creneau creneau = creneauLibre(req.creneauId());
        creneau.reserver(); // le @Version du créneau détecte une double réservation concurrente
        RendezVous rdv = new RendezVous(nouvelId("RDV"), req.patientId(), creneau.getId(), creneau.getMedecin(),
                creneau.getSpecialite(), creneau.getDateHeure(), req.motif(), false, StatutRendezVous.CONFIRME);
        log.info("[REST] Rendez-vous {} réservé pour {} ({})", rdv.getId(), req.patientId(), creneau.getId());
        return rendezVous.save(rdv);
    }

    @Transactional
    public RendezVous deplacer(String id, RendezVousUpdateRequest req) {
        RendezVous rdv = rendezVous(id);
        if (rdv.getStatut() == StatutRendezVous.ANNULE) {
            throw new ConflitException("Impossible de modifier un rendez-vous annulé");
        }
        if (req.creneauId().equals(rdv.getCreneauId())) {
            throw new ConflitException("Le rendez-vous est déjà sur ce créneau");
        }
        Creneau nouveau = creneauLibre(req.creneauId());
        libererCreneau(rdv.getCreneauId());
        nouveau.reserver();
        rdv.deplacer(nouveau, req.motif());
        return rdv;
    }

    @Transactional
    public void annuler(String id) {
        RendezVous rdv = rendezVous(id);
        if (rdv.getStatut() != StatutRendezVous.ANNULE) {
            libererCreneau(rdv.getCreneauId());
            rdv.annuler(); // on garde la trace (statut ANNULE) au lieu de supprimer
        }
    }

    // ----------------------------------------------------------------- interventions d'urgence

    @Transactional
    public ResultatIntervention declencherIntervention(InterventionRequest req) {
        patient(req.patientId());
        boolean critique = "CRITIQUE".equals(req.priorite());

        // Idempotence métier : une seule ambulance ouverte par patient. Une aggravation (nouvelle alerte critique)
        // est rattachée à l'intervention en cours au lieu d'envoyer une 2e ambulance.
        if (critique) {
            var existante = interventions.findFirstByPatientIdAndStatutAndDateCreationAfterOrderByDateCreationDesc(
                    req.patientId(), "AMBULANCE_ENVOYEE", LocalDateTime.now().minus(FENETRE_REUTILISATION));
            if (existante.isPresent()) {
                log.warn("[REST] Intervention {} déjà ouverte pour {} : alerte {} rattachée (pas de nouvelle ambulance)",
                        existante.get().getId(), req.patientId(), req.alerteId());
                return new ResultatIntervention(existante.get(), true);
            }
        }
        String type = critique ? "AMBULANCE" : "CONSULTATION_URGENCE";
        String statut = critique ? "AMBULANCE_ENVOYEE" : "CONSULTATION_PLANIFIEE";

        RendezVous rdv = new RendezVous(nouvelId("RDV"), req.patientId(), null,
                critique ? "Unité SMUR" : "Service des urgences", "Urgences",
                critique ? LocalDateTime.now() : LocalDateTime.now().plusHours(2),
                req.motif(), true, StatutRendezVous.URGENCE_CONFIRMEE);
        rendezVous.save(rdv);

        Intervention intervention = new Intervention(nouvelId("INT"), req.patientId(), req.alerteId(), type,
                req.priorite(), req.motif(), statut, rdv.getId());
        log.warn("[REST] Intervention {} ({}) pour {} - alerte {}", intervention.getId(), type,
                req.patientId(), req.alerteId());
        return new ResultatIntervention(interventions.save(intervention), false);
    }

    @Transactional(readOnly = true)
    public List<Intervention> interventions(String patientId) {
        return (patientId == null || patientId.isBlank())
                ? interventions.findAllByOrderByDateCreationDesc()
                : interventions.findByPatientIdOrderByDateCreationDesc(patientId);
    }

    // ----------------------------------------------------------------- utilitaires

    private Creneau creneauLibre(String creneauId) {
        Creneau c = creneaux.findById(creneauId)
                .orElseThrow(() -> new RessourceIntrouvableException("Créneau introuvable : " + creneauId));
        if (!c.isDisponible()) {
            throw new ConflitException("Le créneau " + creneauId + " n'est plus disponible");
        }
        return c;
    }

    private void libererCreneau(String creneauId) {
        if (creneauId != null) {
            creneaux.findById(creneauId).ifPresent(Creneau::liberer);
        }
    }

    private static String nouvelId(String prefixe) {
        return prefixe + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
