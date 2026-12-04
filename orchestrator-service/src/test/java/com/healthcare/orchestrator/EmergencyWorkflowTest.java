package com.healthcare.orchestrator;

import com.healthcare.orchestrator.client.GraphqlDashboardClient;
import com.healthcare.orchestrator.client.RestPortalClient;
import com.healthcare.orchestrator.client.SoapInsuranceClient;
import com.healthcare.orchestrator.resilience.CircuitBreaker;
import com.healthcare.orchestrator.resilience.Resilience;
import com.healthcare.orchestrator.workflow.AlerteRecue;
import com.healthcare.orchestrator.workflow.EmergencyWorkflow;
import com.healthcare.orchestrator.workflow.WorkflowExecution;
import com.healthcare.orchestrator.workflow.WorkflowExecution.StatutEtape;
import com.healthcare.soap.insurance.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Tests du processus métier d'urgence (scénarios 2, 3 et 4 du cahier de tests),
 * avec des services simulés : aucun microservice à lancer.
 */
class EmergencyWorkflowTest {

    private SoapInsuranceClient soap;
    private RestPortalClient rest;
    private GraphqlDashboardClient graphql;
    private Resilience resilience;
    private EmergencyWorkflow workflow;

    @BeforeEach
    void setUp() {
        soap = mock(SoapInsuranceClient.class);
        rest = mock(RestPortalClient.class);
        graphql = mock(GraphqlDashboardClient.class);
        resilience = new Resilience(1, 0, 3, 20); // 1 tentative, pas d'attente : tests rapides
        workflow = new EmergencyWorkflow(soap, rest, graphql, resilience);

        when(rest.declencherIntervention(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new RestPortalClient.InterventionDto("INT-1", "P001", "ALT-1", "AMBULANCE", "CRITIQUE",
                        "motif", "AMBULANCE_ENVOYEE", "RDV-1", false));
        when(graphql.publierFiche(anyMap())).thenReturn("FICHE-1");
    }

    private static AlerteRecue alerte(String patientId) {
        return new AlerteRecue("ALT-1", patientId, List.of("TACHYCARDIE"), "CRITIQUE", 9, "FC 150", "gRPC",
                Instant.now());
    }

    private static DossierPatient dossier(String patientId, String vignette) {
        DossierPatient d = new DossierPatient();
        d.setPatientId(patientId);
        d.setNom("Test");
        d.setPrenom("Patient");
        d.setGroupeSanguin("A+");
        d.setCodeVignetteCNAM(vignette);
        return d;
    }

    private static VerifierDroitsCNAMResponse droits(boolean couvert) {
        VerifierDroitsCNAMResponse r = new VerifierDroitsCNAMResponse();
        r.setEstEligible(couvert);
        r.setStatutCouverture(couvert ? StatutCouverture.COUVERT : StatutCouverture.NON_COUVERT);
        r.setTauxRemboursement(couvert ? 80 : 0);
        r.setRegime(Regime.FILIERE_PUBLIQUE);
        r.setMessage(couvert ? "ok" : "Droits expirés");
        return r;
    }

    @Test
    void scenario2_alerteCritiquePatientCouvert() {
        when(soap.consulterDossier("P001")).thenReturn(dossier("P001", "CNAM-1001-2026"));
        when(soap.verifierDroits(eq("P001"), eq("CNAM-1001-2026"), eq("K"))).thenReturn(droits(true));
        EmettreFeuilleDeSoinsResponse feuille = new EmettreFeuilleDeSoinsResponse();
        feuille.setNumeroFeuilleCertifiee("FS-1");
        feuille.setStatutValidation("CERTIFIEE_CNAM");
        feuille.setPartRemboursee(new BigDecimal("200.000"));
        when(soap.emettreFeuille(anyString(), anyString(), anyString(), any())).thenReturn(feuille);

        WorkflowExecution wf = workflow.executer(alerte("P001"));

        assertEquals("TERMINE", wf.getStatut());
        assertEquals(6, wf.getEtapes().size());
        assertTrue(wf.getEtapes().stream().allMatch(e -> e.statut() == StatutEtape.OK));
        assertEquals("COUVERT", wf.getStatutAdministratif());
        assertEquals("AMBULANCE_ENVOYEE", wf.getStatutPriseEnCharge());
        assertEquals("FICHE-1", wf.getFicheId());
    }

    @Test
    void uneAggravationNEnvoiePasUneDeuxiemeAmbulanceNiUneDeuxiemeFeuille() {
        when(soap.consulterDossier("P001")).thenReturn(dossier("P001", "CNAM-1001-2026"));
        when(soap.verifierDroits(eq("P001"), eq("CNAM-1001-2026"), eq("K"))).thenReturn(droits(true));
        when(rest.declencherIntervention(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new RestPortalClient.InterventionDto("INT-1", "P001", "ALT-1", "AMBULANCE", "CRITIQUE",
                        "motif", "AMBULANCE_ENVOYEE", "RDV-1", true));

        WorkflowExecution wf = workflow.executer(alerte("P001"));

        assertEquals("TERMINE", wf.getStatut());
        assertEquals(StatutEtape.IGNOREE, wf.getEtapes().get(4).statut()); // pas de 2e feuille de soins
        verify(soap, never()).emettreFeuille(anyString(), anyString(), anyString(), any());
        verify(graphql).publierFiche(anyMap()); // la fiche existante est mise à jour côté tableau de bord
    }

    @Test
    @SuppressWarnings("unchecked")
    void scenario3_patientNonCouvertMaisPrisEnCharge() {
        when(soap.consulterDossier("P003")).thenReturn(dossier("P003", "CNAM-1003-2024"));
        when(soap.verifierDroits(anyString(), anyString(), anyString())).thenReturn(droits(false));

        WorkflowExecution wf = workflow.executer(alerte("P003"));

        assertEquals("NON_COUVERT", wf.getStatutAdministratif());
        verify(rest).declencherIntervention(eq("P003"), eq("CRITIQUE"), anyString(), eq("ALT-1")); // jamais bloqué
        verify(soap, never()).emettreFeuille(anyString(), anyString(), anyString(), any());
        assertEquals(StatutEtape.IGNOREE, wf.getEtapes().get(4).statut()); // facturation différée
        verify(graphql).publierFiche(argThat((Map<String, Object> m) -> "NON_COUVERT".equals(m.get("statutAdministratif"))));
    }

    @Test
    void scenario4_soapIndisponibleModeDegrade() {
        when(soap.consulterDossier(anyString())).thenThrow(new RuntimeException("Connection refused"));

        WorkflowExecution wf = workflow.executer(alerte("P001"));

        assertEquals("TERMINE_MODE_DEGRADE", wf.getStatut());
        assertEquals(StatutEtape.DEGRADE, wf.getEtapes().get(1).statut());
        assertEquals("INCONNU", wf.getStatutAdministratif());
        assertEquals(StatutEtape.OK, wf.getEtapes().get(3).statut(), "l'intervention est quand même déclenchée");
        assertEquals("FICHE-1", wf.getFicheId());
    }

    @Test
    void scenario4_restIndisponibleInterventionManuelle() {
        when(soap.consulterDossier("P001")).thenReturn(dossier("P001", "CNAM-1001-2026"));
        when(soap.verifierDroits(anyString(), anyString(), anyString())).thenReturn(droits(true));
        when(rest.declencherIntervention(anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("timeout"));

        WorkflowExecution wf = workflow.executer(alerte("P001"));

        assertEquals("A_DECLENCHER_MANUELLEMENT", wf.getStatutPriseEnCharge());
        assertEquals("TERMINE_MODE_DEGRADE", wf.getStatut());
        verify(graphql).publierFiche(anyMap()); // le médecin est quand même informé
    }

    @Test
    void circuitBreakerSOuvreApres3EchecsEtNAppellePlusLeService() {
        when(soap.consulterDossier(anyString())).thenThrow(new RuntimeException("Connection refused"));

        for (int i = 0; i < 4; i++) {
            workflow.executer(new AlerteRecue("ALT-" + i, "P001", List.of("CHUTE"), "CRITIQUE", 8, "chute", "gRPC",
                    Instant.now()));
        }

        verify(soap, times(3)).consulterDossier(anyString()); // le 4e appel n'est pas tenté
        CircuitBreaker.Snapshot etat = resilience.etats().stream().filter(s -> s.service().equals("SOAP"))
                .findFirst().orElseThrow();
        assertEquals(CircuitBreaker.Etat.OUVERT, etat.etat());
    }
}
