package com.healthcare.orchestrator.client;

import com.healthcare.orchestrator.resilience.ErreurMetierException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Client GraphQL : une mutation GraphQL est un simple POST HTTP de {query, variables} sur /graphql.
 */
@Component
public class GraphqlDashboardClient {

    private static final String MUTATION = """
            mutation Publier($input: InterventionUrgenceInput!) {
              enregistrerInterventionUrgence(input: $input) { id statutPriseEnCharge }
            }""";

    private final RestClient restClient;
    private final String url;

    public GraphqlDashboardClient(@Value("${services.graphql.url}") String url) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.url = url;
    }

    /** @return l'identifiant de la fiche créée */
    @SuppressWarnings("unchecked")
    public String publierFiche(Map<String, Object> input) {
        Map<String, Object> reponse = restClient.post().uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("query", MUTATION, "variables", Map.of("input", input)))
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Object>>() {
                });
        if (reponse == null) {
            throw new IllegalStateException("Réponse GraphQL vide");
        }
        Object erreurs = reponse.get("errors");
        if (erreurs instanceof List<?> liste && !liste.isEmpty()) {
            throw new ErreurMetierException("GraphQL errors : " + liste, null);
        }
        Map<String, Object> data = (Map<String, Object>) reponse.get("data");
        Map<String, Object> fiche = (Map<String, Object>) data.get("enregistrerInterventionUrgence");
        return (String) fiche.get("id");
    }
}
