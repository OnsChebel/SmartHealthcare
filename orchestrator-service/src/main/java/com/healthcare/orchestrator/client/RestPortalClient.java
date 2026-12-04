package com.healthcare.orchestrator.client;

import com.healthcare.orchestrator.resilience.ErreurMetierException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Client REST de l'orchestrateur : déclenchement de l'intervention d'urgence (POST JSON). */
@Component
public class RestPortalClient {

    public record InterventionDto(String id, String patientId, String alerteId, String type, String priorite,
                                  String motif, String statut, String rendezVousId, boolean reutilisee) {
    }

    private final RestClient restClient;

    public RestPortalClient(@Value("${services.rest.url}") String baseUrl) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    public InterventionDto declencherIntervention(String patientId, String priorite, String motif, String alerteId) {
        Map<String, Object> corps = new LinkedHashMap<>(); // (Map.of refuse les valeurs null)
        corps.put("patientId", patientId);
        corps.put("priorite", priorite);
        corps.put("motif", motif);
        corps.put("alerteId", alerteId);
        try {
            return restClient.post().uri("/api/rest/interventions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-User-Role", "SERVICE")
                    .body(corps)
                    .retrieve()
                    .body(InterventionDto.class);
        } catch (HttpClientErrorException e) {
            throw new ErreurMetierException("REST " + e.getStatusCode() + " : " + e.getResponseBodyAsString(), e);
        }
    }
}
