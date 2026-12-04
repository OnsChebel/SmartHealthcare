package com.healthcare.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Tests de sécurité de la gateway (les microservices n'ont pas besoin d'être lancés :
 * les refus 401/403 sont décidés AVANT le routage).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewaySecurityTest {

    @Value("${local.server.port}")
    private int port;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(10)).build();
    }

    private String token(String user, String password) {
        Map<?, ?> body = client.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", user, "password", password))
                .exchange().expectStatus().isOk()
                .expectBody(Map.class).returnResult().getResponseBody();
        return (String) body.get("token");
    }

    @Test
    void mauvaisMotDePasseRefuse() {
        client.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("username", "admin", "password", "faux"))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void sansJetonAccesRefuse401() {
        client.get().uri("/api/rest/creneaux").exchange().expectStatus().isUnauthorized();
        client.post().uri("/graphql").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void jetonFalsifieRefuse() {
        client.get().uri("/api/rest/creneaux").header("Authorization", "Bearer abc.def.ghi")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void unPatientNAccedePasAuTableauDeBordNiAuSoap() {
        String jeton = token("sami", "patient123");
        client.post().uri("/graphql").header("Authorization", "Bearer " + jeton)
                .exchange().expectStatus().isForbidden();
        client.get().uri("/api/orchestrateur/workflows").header("Authorization", "Bearer " + jeton)
                .exchange().expectStatus().isForbidden();
        client.post().uri("/ws").header("Authorization", "Bearer " + jeton)
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void unMedecinPasseLaSecuriteVersLeTableauDeBord() {
        String jeton = token("dr.benali", "medecin123");
        // le service GraphQL n'est pas lancé pendant ce test : on vérifie seulement que la sécurité laisse passer
        int statut = client.post().uri("/graphql").header("Authorization", "Bearer " + jeton)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("query", "{ indicateurs { patientsSuivis } }"))
                .exchange().returnResult(String.class).getStatus().value();
        assertNotEquals(401, statut);
        assertNotEquals(403, statut);
    }

    @Test
    void santePublique() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
    }
}
