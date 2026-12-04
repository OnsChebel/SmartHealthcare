package com.healthcare.orchestrator.web;

import com.healthcare.orchestrator.client.TelemetryAlertSubscriber;
import com.healthcare.orchestrator.resilience.Resilience;
import com.healthcare.orchestrator.workflow.AlerteRecue;
import com.healthcare.orchestrator.workflow.WorkflowEngine;
import com.healthcare.orchestrator.workflow.WorkflowExecution;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** API de supervision de l'orchestrateur : historique des workflows, santé des services, alerte manuelle. */
@RestController
@RequestMapping("/api/orchestrateur")
public class OrchestratorController {

    public record AlerteManuelle(String patientId, String priorite, String typeAlerte, String description) {
    }

    private final WorkflowEngine engine;
    private final Resilience resilience;
    private final TelemetryAlertSubscriber abonnement;
    private final Map<String, String> healthUrls = new LinkedHashMap<>();
    private final RestClient sonde;

    public OrchestratorController(WorkflowEngine engine, Resilience resilience, TelemetryAlertSubscriber abonnement,
                                  @Value("${services.soap.url}") String soapUrl,
                                  @Value("${services.rest.url}") String restUrl,
                                  @Value("${services.graphql.url}") String graphqlUrl,
                                  @Value("${services.telemetry.http-url}") String telemetryUrl) {
        this.engine = engine;
        this.resilience = resilience;
        this.abonnement = abonnement;
        healthUrls.put("SOAP", soapUrl.replaceFirst("/ws/?$", "") + "/actuator/health");
        healthUrls.put("REST", restUrl + "/actuator/health");
        healthUrls.put("GraphQL", graphqlUrl.replaceFirst("/graphql/?$", "") + "/actuator/health");
        healthUrls.put("gRPC", telemetryUrl + "/actuator/health");
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build());
        factory.setReadTimeout(Duration.ofSeconds(1));
        this.sonde = RestClient.builder().requestFactory(factory).build();
    }

    @GetMapping("/workflows")
    public List<WorkflowExecution> workflows() {
        return engine.executions();
    }

    @GetMapping("/workflows/{id}")
    public ResponseEntity<WorkflowExecution> workflow(@PathVariable String id) {
        return engine.execution(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    /** Déclaration manuelle d'une alerte (démo / tests sans capteur) : même workflow que via gRPC. */
    @PostMapping("/alertes")
    public ResponseEntity<Map<String, Object>> declarer(@RequestBody AlerteManuelle a) {
        if (a.patientId() == null || !a.patientId().matches("P\\d{3}")) {
            return ResponseEntity.badRequest().body(Map.of("erreur", "patientId invalide (format P001)"));
        }
        String priorite = a.priorite() == null ? "CRITIQUE" : a.priorite();
        String type = a.typeAlerte() == null ? "TACHYCARDIE" : a.typeAlerte();
        AlerteRecue alerte = new AlerteRecue("MAN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                a.patientId(), List.of(type), priorite, "CRITIQUE".equals(priorite) ? 8 : 5,
                a.description() == null ? "Alerte déclarée manuellement : " + type : a.description(),
                "HTTP (manuel)", Instant.now());
        engine.soumettre(alerte);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("alerteId", alerte.alerteId(),
                "message", "Alerte mise en file de traitement"));
    }

    /** Santé de l'écosystème : sonde /actuator/health + état des disjoncteurs + abonnement gRPC. */
    @GetMapping("/sante")
    public Map<String, Object> sante() {
        Map<String, Object> services = new LinkedHashMap<>();
        healthUrls.forEach((nom, url) -> services.put(nom, sonder(url)));
        Map<String, Object> grpc = new LinkedHashMap<>();
        grpc.put("abonne", abonnement.isAbonne());
        grpc.put("etatCanal", abonnement.getEtatCanal());
        grpc.put("derniereAlerteRecue", abonnement.getDerniereAlerteRecue());
        grpc.put("derniereErreur", abonnement.getDerniereErreur());

        Map<String, Object> reponse = new LinkedHashMap<>();
        reponse.put("services", services);
        reponse.put("disjoncteurs", resilience.etats());
        reponse.put("abonnementAlertesGrpc", grpc);
        reponse.put("alertesEnAttente", engine.tailleFile());
        reponse.put("workflowsExecutes", engine.executions().size());
        return reponse;
    }

    private String sonder(String url) {
        try {
            sonde.get().uri(url).retrieve().toBodilessEntity();
            return "UP";
        } catch (RuntimeException e) {
            return "DOWN";
        }
    }
}
