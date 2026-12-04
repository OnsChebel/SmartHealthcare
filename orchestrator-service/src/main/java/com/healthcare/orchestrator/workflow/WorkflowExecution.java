package com.healthcare.orchestrator.workflow;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Historique TRAÇABLE d'une exécution du processus d'urgence (valeur ajoutée n°2) :
 * chaque étape est horodatée avec son protocole, son statut, sa durée et un message lisible.
 */
public class WorkflowExecution {

    public enum StatutEtape { OK, DEGRADE, ECHEC, IGNOREE }

    public record Etape(int ordre, String nom, String protocole, StatutEtape statut, String message, long dureeMs,
                        Instant horodatage) {
    }

    private final String id = "WF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    private final AlerteRecue alerte;
    private final Instant debut = Instant.now();
    private final List<Etape> etapes = Collections.synchronizedList(new ArrayList<>());
    private volatile Instant fin;
    private volatile String statut = "EN_COURS";

    // Résumé métier (affiché sur le frontend et publié dans GraphQL)
    private volatile String nomPatient;
    private volatile String statutAdministratif = "INCONNU";
    private volatile Integer tauxRemboursement;
    private volatile String interventionId;
    private volatile String rendezVousId;
    private volatile String statutPriseEnCharge = "A_DECLENCHER_MANUELLEMENT";
    private volatile String ficheId;
    private volatile String feuilleSoinsId;

    public WorkflowExecution(AlerteRecue alerte) {
        this.alerte = alerte;
    }

    public void ajouterEtape(String nom, String protocole, StatutEtape statut, String message, long dureeMs) {
        etapes.add(new Etape(etapes.size() + 1, nom, protocole, statut, message, dureeMs, Instant.now()));
    }

    public void terminer() {
        boolean degrade = etapes.stream().anyMatch(e -> e.statut() == StatutEtape.ECHEC || e.statut() == StatutEtape.DEGRADE);
        statut = degrade ? "TERMINE_MODE_DEGRADE" : "TERMINE";
        fin = Instant.now();
    }

    public String getId() { return id; }
    public AlerteRecue getAlerte() { return alerte; }
    public Instant getDebut() { return debut; }
    public Instant getFin() { return fin; }
    public String getStatut() { return statut; }
    public List<Etape> getEtapes() { return List.copyOf(etapes); }
    public Long getDureeTotaleMs() { return fin == null ? null : fin.toEpochMilli() - debut.toEpochMilli(); }
    /** Latence entre la réception de l'alerte et la fin du workflow (indicateur de performance). */
    public Long getLatenceAlerteMs() { return fin == null ? null : fin.toEpochMilli() - alerte.recueA().toEpochMilli(); }

    public String getNomPatient() { return nomPatient; }
    public void setNomPatient(String v) { nomPatient = v; }
    public String getStatutAdministratif() { return statutAdministratif; }
    public void setStatutAdministratif(String v) { statutAdministratif = v; }
    public Integer getTauxRemboursement() { return tauxRemboursement; }
    public void setTauxRemboursement(Integer v) { tauxRemboursement = v; }
    public String getInterventionId() { return interventionId; }
    public void setInterventionId(String v) { interventionId = v; }
    public String getRendezVousId() { return rendezVousId; }
    public void setRendezVousId(String v) { rendezVousId = v; }
    public String getStatutPriseEnCharge() { return statutPriseEnCharge; }
    public void setStatutPriseEnCharge(String v) { statutPriseEnCharge = v; }
    public String getFicheId() { return ficheId; }
    public void setFicheId(String v) { ficheId = v; }
    public String getFeuilleSoinsId() { return feuilleSoinsId; }
    public void setFeuilleSoinsId(String v) { feuilleSoinsId = v; }
}
