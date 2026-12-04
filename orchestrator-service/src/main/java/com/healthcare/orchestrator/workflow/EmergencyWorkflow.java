package com.healthcare.orchestrator.workflow;

import com.healthcare.orchestrator.client.GraphqlDashboardClient;
import com.healthcare.orchestrator.client.RestPortalClient;
import com.healthcare.orchestrator.client.SoapInsuranceClient;
import com.healthcare.orchestrator.resilience.ErreurMetierException;
import com.healthcare.orchestrator.resilience.Resilience;
import com.healthcare.orchestrator.resilience.ServiceIndisponibleException;
import com.healthcare.orchestrator.workflow.WorkflowExecution.StatutEtape;
import com.healthcare.soap.insurance.DossierPatient;
import com.healthcare.soap.insurance.EmettreFeuilleDeSoinsResponse;
import com.healthcare.soap.insurance.VerifierDroitsCNAMResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * PROCESSUS MÉTIER : prise en charge automatisée d'une alerte médicale à domicile.
 * Écrit comme un processus BPEL (chapitre 2) : receive -> invoke -> switch -> invoke ...
 *
 *  1. RECEIVE  alerte temps réel ........................................ gRPC (streaming serveur)
 *  2. INVOKE   consulterDossierPatient ...................................... SOAP
 *  3. INVOKE   verifierDroitsCNAM ........................................... SOAP
 *  4. INVOKE   déclencher l'intervention (ambulance / consultation urgente) . REST
 *  5. SWITCH   couvert ? emettreFeuilleDeSoins : facturation différée ....... SOAP
 *  6. INVOKE   publier la fiche d'intervention enrichie ..................... GraphQL (mutation)
 *
 * Règle d'or : un problème ADMINISTRATIF (non couvert, SOAP en panne) ne bloque JAMAIS la prise en charge.
 */
@Component
public class EmergencyWorkflow {

    private static final Logger log = LoggerFactory.getLogger(EmergencyWorkflow.class);

    private final SoapInsuranceClient soap;
    private final RestPortalClient rest;
    private final GraphqlDashboardClient graphql;
    private final Resilience resilience;

    public EmergencyWorkflow(SoapInsuranceClient soap, RestPortalClient rest, GraphqlDashboardClient graphql,
                             Resilience resilience) {
        this.soap = soap;
        this.rest = rest;
        this.graphql = graphql;
        this.resilience = resilience;
    }

    public WorkflowExecution executer(AlerteRecue alerte) {
        WorkflowExecution wf = new WorkflowExecution(alerte);
        String patientId = alerte.patientId();
        boolean critique = "CRITIQUE".equals(alerte.priorite());
        String lettreCle = critique ? "K" : "C";
        log.warn("[{}] Début du workflow pour l'alerte {} ({}, patient {})", wf.getId(), alerte.alerteId(),
                alerte.priorite(), patientId);

        // 1. RECEIVE ---------------------------------------------------------------------------
        wf.ajouterEtape("RECEPTION_ALERTE", alerte.source(), StatutEtape.OK,
                "Alerte " + alerte.priorite() + " (score " + alerte.scoreRisque() + ") : " + alerte.description(), 0);

        // 2. SOAP : dossier patient --------------------------------------------------------------
        DossierPatient dossier = etape(wf, "CONSULTER_DOSSIER_PATIENT", "SOAP", () -> resilience.appeler("SOAP",
                () -> soap.consulterDossier(patientId)), (DossierPatient d) -> {
            wf.setNomPatient(d.getPrenom() + " " + d.getNom());
            return "Dossier de " + d.getPrenom() + " " + d.getNom() + " - groupe " + d.getGroupeSanguin()
                    + ", allergies " + d.getAllergies() + ", antécédents " + d.getAntecedents();
        }, "statut administratif INCONNU, prise en charge maintenue");

        // 3. SOAP : droits CNAM ------------------------------------------------------------------
        VerifierDroitsCNAMResponse droits = null;
        if (dossier == null) {
            wf.ajouterEtape("VERIFIER_DROITS_CNAM", "SOAP", StatutEtape.IGNOREE,
                    "Vignette CNAM inconnue (dossier indisponible) : vérification reportée", 0);
        } else {
            droits = etape(wf, "VERIFIER_DROITS_CNAM", "SOAP", () -> resilience.appeler("SOAP",
                    () -> soap.verifierDroits(patientId, dossier.getCodeVignetteCNAM(), lettreCle)), (VerifierDroitsCNAMResponse d) -> {
                wf.setStatutAdministratif(d.getStatutCouverture().value());
                wf.setTauxRemboursement(d.getTauxRemboursement());
                return d.isEstEligible()
                        ? "COUVERT à " + d.getTauxRemboursement() + " % (" + d.getRegime().value() + ")"
                        : "NON COUVERT (" + d.getMessage() + ") -> prise en charge MAINTENUE (urgence vitale)";
            }, "statut administratif INCONNU, prise en charge maintenue");
        }

        // 4. REST : intervention -----------------------------------------------------------------
        RestPortalClient.InterventionDto intervention = etape(wf, "DECLENCHER_INTERVENTION", "REST",
                () -> resilience.appeler("REST", () -> rest.declencherIntervention(patientId, alerte.priorite(),
                        alerte.description(), alerte.alerteId())), (RestPortalClient.InterventionDto i) -> {
                    wf.setInterventionId(i.id());
                    wf.setRendezVousId(i.rendezVousId());
                    wf.setStatutPriseEnCharge(i.statut());
                    if (i.reutilisee()) {
                        return "Intervention " + i.id() + " DÉJÀ OUVERTE pour ce patient : aggravation rattachée, "
                                + "pas de nouvelle ambulance";
                    }
                    return i.type() + " -> " + i.statut() + " (intervention " + i.id() + ", RDV " + i.rendezVousId() + ")";
                }, "intervention à déclencher MANUELLEMENT par la régulation");
        // 5. SWITCH : facturation ---------------------------------------------------------------
        if (intervention != null && intervention.reutilisee()) {
            wf.ajouterEtape("EMETTRE_FEUILLE_DE_SOINS", "SOAP", StatutEtape.IGNOREE,
                    "Feuille de soins déjà gérée pour l'intervention en cours " + intervention.id(), 0);
        } else if (droits != null && droits.isEstEligible() && intervention != null) {
            String vignette = dossier.getCodeVignetteCNAM();
            BigDecimal montant = critique ? new BigDecimal("250.000") : new BigDecimal("60.000");
            etape(wf, "EMETTRE_FEUILLE_DE_SOINS", "SOAP", () -> resilience.appeler("SOAP",
                    () -> soap.emettreFeuille(patientId, vignette, lettreCle, montant)), (EmettreFeuilleDeSoinsResponse f) -> {
                wf.setFeuilleSoinsId(f.getNumeroFeuilleCertifiee());
                return "Feuille " + f.getNumeroFeuilleCertifiee() + " " + f.getStatutValidation() + " - part remboursée "
                        + f.getPartRemboursee() + " TND";
            }, "facturation différée");
        } else {
            wf.ajouterEtape("EMETTRE_FEUILLE_DE_SOINS", "SOAP", StatutEtape.IGNOREE,
                    "Facturation différée (statut administratif " + wf.getStatutAdministratif()
                            + ") : régularisation après la prise en charge", 0);
        }

        // 6. GraphQL : fiche d'intervention ---------------------------------------------------------
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("patientId", patientId);
        input.put("alerteId", alerte.alerteId());
        input.put("typeAlerte", alerte.typePrincipal());
        input.put("priorite", alerte.priorite());
        input.put("scoreRisque", alerte.scoreRisque());
        input.put("statutAdministratif", wf.getStatutAdministratif());
        input.put("tauxRemboursement", wf.getTauxRemboursement());
        input.put("interventionId", wf.getInterventionId());
        input.put("rendezVousUrgenceId", wf.getRendezVousId());
        input.put("statutPriseEnCharge", wf.getStatutPriseEnCharge());
        input.put("workflowId", wf.getId());
        etape(wf, "PUBLIER_FICHE_TABLEAU_DE_BORD", "GraphQL",
                () -> resilience.appeler("GraphQL", () -> graphql.publierFiche(input)), (String id) -> {
                    wf.setFicheId(id);
                    return "Fiche " + id + " visible sur le tableau de bord médecin";
                }, "fiche non publiée : consultable dans l'historique du workflow");

        wf.terminer();
        log.warn("[{}] Fin du workflow : {} en {} ms", wf.getId(), wf.getStatut(), wf.getDureeTotaleMs());
        return wf;
    }

    /**
     * Exécute une étape : chronomètre, journalise, et transforme les erreurs en statut d'étape
     * (DEGRADE si service indisponible, ECHEC si erreur métier) sans jamais interrompre le processus.
     */
    private <T> T etape(WorkflowExecution wf, String nom, String protocole, Supplier<T> appel,
                        java.util.function.Function<T, String> succes, String consequenceSiPanne) {
        long t0 = System.currentTimeMillis();
        try {
            T resultat = appel.get();
            wf.ajouterEtape(nom, protocole, StatutEtape.OK, succes.apply(resultat), System.currentTimeMillis() - t0);
            return resultat;
        } catch (ServiceIndisponibleException e) {
            log.error("[{}] {} : {}", wf.getId(), nom, e.getMessage());
            wf.ajouterEtape(nom, protocole, StatutEtape.DEGRADE, e.getMessage() + " -> " + consequenceSiPanne,
                    System.currentTimeMillis() - t0);
        } catch (ErreurMetierException e) {
            log.error("[{}] {} : {}", wf.getId(), nom, e.getMessage());
            wf.ajouterEtape(nom, protocole, StatutEtape.ECHEC, e.getMessage() + " -> " + consequenceSiPanne,
                    System.currentTimeMillis() - t0);
        } catch (RuntimeException e) {
            log.error("[{}] {} : erreur inattendue", wf.getId(), nom, e);
            wf.ajouterEtape(nom, protocole, StatutEtape.ECHEC, "Erreur inattendue : " + e.getMessage(),
                    System.currentTimeMillis() - t0);
        }
        return null;
    }
}
