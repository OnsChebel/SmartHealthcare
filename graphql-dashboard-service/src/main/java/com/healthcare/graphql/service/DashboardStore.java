package com.healthcare.graphql.service;

import com.healthcare.graphql.client.PatientIntrouvableException;
import com.healthcare.graphql.model.Types.*;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Données propres au tableau de bord : dossiers de suivi (service, pathologie, niveau de risque)
 * et fiches d'intervention d'urgence publiées par l'orchestrateur. Données fictives.
 */
@Service
public class DashboardStore {

    private final Map<String, PatientDossier> dossiers = new ConcurrentHashMap<>();
    private final List<FicheInterventionUrgence> fiches = new CopyOnWriteArrayList<>();

    public DashboardStore() {
        ajouter(new PatientDossier("P001", "Cardiologie", "Insuffisance cardiaque", NiveauRisque.ELEVE, "Dr. Ben Ali"));
        ajouter(new PatientDossier("P002", "Endocrinologie", "Diabète de type 2", NiveauRisque.MODERE, "Dr. Trabelsi"));
        ajouter(new PatientDossier("P003", "Pneumologie", "BPCO", NiveauRisque.ELEVE, "Dr. Jaziri"));
        ajouter(new PatientDossier("P004", "Pneumologie", "Asthme", NiveauRisque.FAIBLE, "Dr. Jaziri"));
    }

    private void ajouter(PatientDossier d) {
        dossiers.put(d.patientId(), d);
    }

    public PatientDossier dossier(String patientId) {
        PatientDossier d = dossiers.get(patientId);
        if (d == null) {
            throw new PatientIntrouvableException(patientId);
        }
        return d;
    }

    public Optional<PatientDossier> dossierOptionnel(String patientId) {
        return Optional.ofNullable(dossiers.get(patientId));
    }

    public List<PatientDossier> filtrer(String service, String pathologie, NiveauRisque niveau) {
        return dossiers.values().stream()
                .filter(d -> service == null || d.serviceHospitalier().equalsIgnoreCase(service))
                .filter(d -> pathologie == null || d.pathologie().toLowerCase().contains(pathologie.toLowerCase()))
                .filter(d -> niveau == null || d.niveauRisque() == niveau)
                .sorted(Comparator.comparing(PatientDossier::patientId))
                .toList();
    }

    public PatientDossier changerNiveau(String patientId, NiveauRisque niveau) {
        PatientDossier maj = dossier(patientId).avecNiveau(niveau);
        dossiers.put(patientId, maj);
        return maj;
    }

    public FicheInterventionUrgence enregistrer(InterventionUrgenceInput in) {
        dossier(in.patientId()); // le patient doit être suivi
        FicheInterventionUrgence fiche = new FicheInterventionUrgence(
                "FICHE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                in.patientId(), in.alerteId(), in.typeAlerte(), in.priorite(), in.scoreRisque(),
                in.statutAdministratif(), in.tauxRemboursement(), in.interventionId(), in.rendezVousUrgenceId(),
                in.statutPriseEnCharge(), in.workflowId(), Instant.now().toString());
        // Une seule fiche par intervention : une aggravation met à jour la fiche existante (même identifiant).
        FicheInterventionUrgence existante = in.interventionId() == null ? null : fiches.stream()
                .filter(f -> in.interventionId().equals(f.interventionId())).findFirst().orElse(null);
        if (existante != null) {
            int scoreMax = Math.max(existante.scoreRisque() == null ? 0 : existante.scoreRisque(),
                    in.scoreRisque() == null ? 0 : in.scoreRisque());
            fiche = new FicheInterventionUrgence(existante.id(), in.patientId(), in.alerteId(), in.typeAlerte(),
                    in.priorite(), scoreMax, in.statutAdministratif(), in.tauxRemboursement(), in.interventionId(),
                    in.rendezVousUrgenceId(), in.statutPriseEnCharge(), in.workflowId(), Instant.now().toString());
            fiches.remove(existante);
        }
        fiches.add(0, fiche);
        // Une urgence critique fait passer le patient en risque CRITIQUE sur le tableau de bord.
        if (in.priorite() == Priorite.CRITIQUE) {
            changerNiveau(in.patientId(), NiveauRisque.CRITIQUE);
        }
        return fiche;
    }

    public List<FicheInterventionUrgence> fiches(String patientId, StatutAdministratif statut) {
        return fiches.stream()
                .filter(f -> patientId == null || f.patientId().equals(patientId))
                .filter(f -> statut == null || f.statutAdministratif() == statut)
                .toList();
    }

    public Indicateurs indicateurs() {
        List<CompteurNiveau> parNiveau = Arrays.stream(NiveauRisque.values())
                .map(n -> new CompteurNiveau(n, (int) dossiers.values().stream().filter(d -> d.niveauRisque() == n).count()))
                .toList();
        return new Indicateurs(dossiers.size(), parNiveau, fiches.size(),
                (int) fiches.stream().filter(f -> f.statutPriseEnCharge() == StatutPriseEnCharge.AMBULANCE_ENVOYEE).count(),
                // patients DISTINCTS non couverts pris en charge (et non le nombre de fiches)
                (int) fiches.stream().filter(f -> f.statutAdministratif() == StatutAdministratif.NON_COUVERT)
                        .map(FicheInterventionUrgence::patientId).distinct().count());
    }
}
