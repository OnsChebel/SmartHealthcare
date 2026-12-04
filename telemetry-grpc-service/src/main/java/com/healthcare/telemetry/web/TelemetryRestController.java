package com.healthcare.telemetry.web;

import com.healthcare.telemetry.domain.TelemetryProcessor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * API HTTP de consultation (le navigateur ne parle pas gRPC nativement) :
 * le client Web lit les alertes et les indicateurs via la gateway.
 */
@RestController
@RequestMapping("/api/telemetrie")
public class TelemetryRestController {

    private final TelemetryProcessor processor;
    private final SimulationService simulation;

    public TelemetryRestController(TelemetryProcessor processor, SimulationService simulation) {
        this.processor = processor;
        this.simulation = simulation;
    }

    @GetMapping("/alertes")
    public List<Views.AlerteView> alertes(@RequestParam(required = false) String patientId,
                                          @RequestParam(defaultValue = "20") int limite) {
        return processor.alertesRecentes(patientId, limite).stream().map(Views.AlerteView::from).toList();
    }

    @GetMapping("/patients/{patientId}/constantes")
    public ResponseEntity<Views.ConstantesView> constantes(@PathVariable String patientId) {
        return processor.derniereMesure(patientId)
                .map(m -> ResponseEntity.ok(Views.ConstantesView.from(m)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/statistiques")
    public Map<String, Object> statistiques() {
        return processor.statistiques();
    }

    /** Déclenche un capteur virtuel (scénarios : NORMAL, CRITIQUE, CHUTE, INVALIDE). */
    @PostMapping("/simulation")
    public Views.SimulationResult simuler(@RequestBody Views.SimulationRequest request) throws InterruptedException {
        return simulation.simuler(request);
    }
}
