package com.healthcare.soap_insurance_service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.test.server.MockWebServiceClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.ws.test.server.RequestCreators.withPayload;
import static org.springframework.ws.test.server.ResponseMatchers.*;

/**
 * Tests d'intégration SOAP : messages XML réels -> endpoint -> réponse XML,
 * avec validation XSD (PayloadValidatingInterceptor) et SOAP Faults.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InsuranceEndpointIntegrationTest {

    private static final Map<String, String> NS = Map.of("ins", "http://healthcare.com/soap/insurance");

    @Autowired
    private ApplicationContext applicationContext;

    @Value("${local.server.port}")
    private int port;

    private MockWebServiceClient client;

    @BeforeEach
    void setUp() throws Exception {
        client = MockWebServiceClient.createClient(applicationContext);
    }

    private static ClassPathResource sample(String name) {
        return new ClassPathResource("soap-samples/" + name);
    }

    @Test
    void verifierDroitsPatientCouvert() throws Exception {
        client.sendRequest(withPayload(sample("verifierDroitsCNAM-P001.xml")))
                .andExpect(noFault())
                .andExpect(validPayload(new ClassPathResource("xsd/insurance.xsd")))
                .andExpect(xpath("//ins:estEligible", NS).evaluatesTo("true"))
                .andExpect(xpath("//ins:tauxRemboursement", NS).evaluatesTo(80));
    }

    @Test
    void verifierDroitsPatientNonCouvertNeProduitPasDeFault() throws Exception {
        client.sendRequest(withPayload(sample("verifierDroitsCNAM-P003-non-couvert.xml")))
                .andExpect(noFault())
                .andExpect(xpath("//ins:statutCouverture", NS).evaluatesTo("NON_COUVERT"))
                .andExpect(xpath("//ins:tauxRemboursement", NS).evaluatesTo(0));
    }

    @Test
    void requeteNonConformeAuXsdRenvoieUnClientFault() throws Exception {
        client.sendRequest(withPayload(sample("verifierDroitsCNAM-invalide.xml")))
                .andExpect(clientOrSenderFault());
    }

    @Test
    void patientInconnuRenvoieUnSoapFaultMetier() throws Exception {
        client.sendRequest(withPayload(sample("consulterDossierPatient-P999-inconnu.xml")))
                .andExpect(clientOrSenderFault());
    }

    @Test
    void consulterDossierPatient() throws Exception {
        client.sendRequest(withPayload(sample("consulterDossierPatient-P001.xml")))
                .andExpect(noFault())
                .andExpect(xpath("//ins:dossier/ins:nom", NS).evaluatesTo("Mansouri"))
                .andExpect(xpath("//ins:dossier/ins:statutCouverture", NS).evaluatesTo("COUVERT"));
    }

    @Test
    void emettreFeuilleDeSoinsPuisHistorique() throws Exception {
        client.sendRequest(withPayload(sample("emettreFeuilleDeSoins-P001.xml")))
                .andExpect(noFault())
                .andExpect(xpath("//ins:statutValidation", NS).evaluatesTo("CERTIFIEE_CNAM"))
                .andExpect(xpath("//ins:partRemboursee", NS).evaluatesTo(40.0));

        client.sendRequest(withPayload(sample("consulterHistorique-P001.xml")))
                .andExpect(noFault())
                .andExpect(xpath("count(//ins:feuillesDeSoins) >= 3", NS).evaluatesTo(true));
    }

    @Test
    void comparerGaranties() throws Exception {
        client.sendRequest(withPayload(sample("comparerGaranties.xml")))
                .andExpect(noFault())
                .andExpect(xpath("//ins:tauxRegimeA", NS).evaluatesTo(50))
                .andExpect(xpath("//ins:tauxRegimeB", NS).evaluatesTo(80));
    }

    /** Test de contrat : le WSDL publié déclare bien les 5 opérations et les SOAP Faults. */
    @Test
    void wsdlPublieContientLesOperationsEtLesFaults() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ws/insurance.wsdl")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        String wsdl = response.body();
        for (String op : new String[]{"verifierDroitsCNAM", "emettreFeuilleDeSoins", "consulterHistorique",
                "comparerGaranties", "consulterDossierPatient"}) {
            assertTrue(wsdl.contains("operation name=\"" + op + "\""), "Opération absente du WSDL : " + op);
        }
        assertTrue(wsdl.contains("consulterDossierPatientFault"), "Le WSDL doit déclarer les SOAP Faults");
    }
}