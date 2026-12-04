package com.healthcare.graphql.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/** Consommateur du service REST (portail patient). */
@Component
public class RestPortalClient {

    public record PatientProfil(String patientId, String nom, String prenom, String telephone, String email,
                                String adresse, String codeVignetteCNAM) {
    }

    public record Ordonnance(String id, String dateEmission, String medecinPrescripteur, boolean active,
                             List<String> medicaments) {
    }

    private final RestClient restClient;

    public RestPortalClient(@Value("${services.rest.url}") String baseUrl) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    public PatientProfil profil(String patientId) {
        try {
            return restClient.get().uri("/api/rest/patients/{id}", patientId).retrieve().body(PatientProfil.class);
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        } catch (RestClientException e) {
            throw new ServiceIndisponibleException("REST", e.getMessage(), e);
        }
    }

    public List<Ordonnance> ordonnances(String patientId) {
        try {
            Ordonnance[] tab = restClient.get().uri("/api/rest/patients/{id}/ordonnances", patientId)
                    .retrieve().body(Ordonnance[].class);
            return tab == null ? List.of() : List.of(tab);
        } catch (HttpClientErrorException.NotFound e) {
            return List.of();
        } catch (RestClientException e) {
            throw new ServiceIndisponibleException("REST", e.getMessage(), e);
        }
    }
}
