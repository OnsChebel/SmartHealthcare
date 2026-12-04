package com.healthcare.graphql;

import com.healthcare.graphql.client.RestPortalClient;
import com.healthcare.graphql.client.ServiceIndisponibleException;
import com.healthcare.graphql.client.SoapInsuranceClient;
import com.healthcare.graphql.client.TelemetryClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Tests GraphQL : requêtes réelles exécutées contre le schéma, sources distantes simulées (mocks).
 * On vérifie : consolidation, sélection des champs (pas d'appel inutile), mutation, erreurs, réponse partielle.
 */
@SpringBootTest
class DashboardGraphQlTest {

    @Autowired
    private ExecutionGraphQlService graphQlService;

    @MockitoBean
    private RestPortalClient rest;
    @MockitoBean
    private SoapInsuranceClient soap;
    @MockitoBean
    private TelemetryClient telemetry;

    private ExecutionGraphQlServiceTester tester;

    @BeforeEach
    void setUp() {
        tester = ExecutionGraphQlServiceTester.create(graphQlService);
        when(rest.profil("P001")).thenReturn(new RestPortalClient.PatientProfil("P001", "Mansouri", "Sami",
                "+216 22 123 456", "s@example.tn", "Tunis", "CNAM-1001-2026"));
        when(rest.ordonnances("P001")).thenReturn(List.of(
                new RestPortalClient.Ordonnance("ORD-101", "2026-10-12", "Dr. Ben Ali", true, List.of("Bisoprolol 5mg"))));
    }

    @Test
    void dossierConsolideEnUneSeuleRequete() {
        tester.document("""
                        { patientDashboard(patientId: "P001") {
                            nomComplet serviceHospitalier niveauRisque traitementEnCours } }""")
                .execute()
                .path("patientDashboard.nomComplet").entity(String.class).isEqualTo("Sami Mansouri")
                .path("patientDashboard.serviceHospitalier").entity(String.class).isEqualTo("Cardiologie")
                .path("patientDashboard.traitementEnCours[0]").entity(String.class).isEqualTo("Bisoprolol 5mg");

        // "couverture" et "dernieresConstantes" n'ont pas été demandés : SOAP et gRPC ne sont pas appelés
        verifyNoInteractions(soap, telemetry);
    }

    @Test
    void reponsePartielleSiUnServiceEstIndisponible() {
        when(telemetry.dernieresConstantes(anyString()))
                .thenThrow(new ServiceIndisponibleException("gRPC télémétrie", "UNAVAILABLE", null));

        tester.document("""
                        { patientDashboard(patientId: "P001") { nomComplet dernieresConstantes { frequenceCardiaque } } }""")
                .execute()
                .errors()
                .satisfy(errors -> {
                    assertEquals(1, errors.size());
                    assertEquals("SERVICE_INDISPONIBLE", errors.get(0).getExtensions().get("code"));
                })
                .path("patientDashboard.nomComplet").entity(String.class).isEqualTo("Sami Mansouri")
                .path("patientDashboard.dernieresConstantes").valueIsNull();
    }

    @Test
    void patientInconnuRenvoieUneErreurNotFound() {
        tester.document("{ patientDashboard(patientId: \"P999\") { patientId } }")
                .execute()
                .errors()
                .satisfy(errors -> assertEquals("NOT_FOUND", errors.get(0).getErrorType().toString()));
    }

    @Test
    void filtrageDynamique() {
        tester.document("{ filtrerPatients(serviceHospitalier: \"Pneumologie\") { patientId } }")
                .execute()
                .path("filtrerPatients[*].patientId").entityList(String.class).containsExactly("P003", "P004");
    }

    @Test
    void mutationPuisConsultationDesFiches() {
        when(telemetry.alertesRecentes(anyString(), anyInt())).thenReturn(List.of());

        tester.document("""
                        mutation { enregistrerInterventionUrgence(input: {
                            patientId: "P003", alerteId: "ALT-1", typeAlerte: "DESATURATION", priorite: CRITIQUE,
                            scoreRisque: 9, statutAdministratif: NON_COUVERT, tauxRemboursement: 0,
                            interventionId: "INT-1", rendezVousUrgenceId: "RDV-1",
                            statutPriseEnCharge: AMBULANCE_ENVOYEE, workflowId: "WF-1" }) { id statutAdministratif } }""")
                .execute()
                .path("enregistrerInterventionUrgence.statutAdministratif").entity(String.class).isEqualTo("NON_COUVERT");

        tester.document("{ interventionsUrgence(patientId: \"P003\") { typeAlerte patient { niveauRisque } } }")
                .execute()
                .path("interventionsUrgence[0].typeAlerte").entity(String.class).isEqualTo("DESATURATION")
                .path("interventionsUrgence[0].patient.niveauRisque").entity(String.class).isEqualTo("CRITIQUE");

        tester.document("{ indicateurs { interventionsNonCouvertes alertesCritiquesRecentes } }")
                .execute()
                .path("indicateurs.interventionsNonCouvertes").entity(Integer.class)
                .satisfies(n -> assertTrue(n >= 1));
    }

    @Test
    void uneAggravationMetAJourLaFicheDeLInterventionSansEnCreerUneAutre() {
        when(telemetry.alertesRecentes(anyString(), anyInt())).thenReturn(List.of());
        String mutation = """
                mutation { enregistrerInterventionUrgence(input: {
                    patientId: "P004", alerteId: "%s", typeAlerte: "DESATURATION", priorite: CRITIQUE,
                    scoreRisque: %d, statutAdministratif: COUVERT, tauxRemboursement: 80,
                    interventionId: "INT-AGGRAVATION", rendezVousUrgenceId: "RDV-9",
                    statutPriseEnCharge: AMBULANCE_ENVOYEE, workflowId: "%s" }) { id scoreRisque } }""";

        String id1 = tester.document(mutation.formatted("ALT-A", 12, "WF-A")).execute()
                .path("enregistrerInterventionUrgence.id").entity(String.class).get();
        tester.document(mutation.formatted("ALT-B", 13, "WF-B")).execute()
                .path("enregistrerInterventionUrgence.id").entity(String.class).isEqualTo(id1)
                .path("enregistrerInterventionUrgence.scoreRisque").entity(Integer.class).isEqualTo(13);

        tester.document("{ interventionsUrgence(patientId: \"P004\") { id } }").execute()
                .path("interventionsUrgence").entityList(Object.class).hasSize(1);
    }
}
