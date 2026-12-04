package com.healthcare.rest.controller;

import com.healthcare.rest.dto.Dtos.InterventionDto;
import com.healthcare.rest.dto.InterventionRequest;
import com.healthcare.rest.service.PortailPatientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/** Interventions d'urgence (étape 3 du workflow : ambulance ou consultation d'urgence). */
@RestController
@RequestMapping(value = "/api/rest/interventions", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Interventions d'urgence", description = "Déclenchées par l'orchestrateur")
public class InterventionController {

    private final PortailPatientService service;

    public InterventionController(PortailPatientService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Déclencher une intervention",
            description = "CRITIQUE -> AMBULANCE (SMUR) ; sinon CONSULTATION_URGENCE. Crée aussi un rendez-vous d'urgence.")
    @ApiResponse(responseCode = "201", description = "Intervention créée")
    @ApiResponse(responseCode = "200", description = "Intervention AMBULANCE déjà ouverte pour ce patient (10 min) : réutilisée")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    @ApiResponse(responseCode = "404", description = "Patient inconnu")
    public ResponseEntity<InterventionDto> declencher(@Valid @RequestBody InterventionRequest request) {
        var resultat = service.declencherIntervention(request);
        InterventionDto dto = InterventionDto.from(resultat.intervention(), resultat.reutilisee());
        if (resultat.reutilisee()) {
            return ResponseEntity.ok(dto); // 200 : intervention déjà ouverte, rien de nouveau créé
        }
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(dto.id()).toUri()).body(dto);
    }

    @GetMapping
    @Operation(summary = "Lister les interventions (filtre patient optionnel)")
    public List<InterventionDto> lister(@RequestParam(required = false) String patientId) {
        return service.interventions(patientId).stream().map(InterventionDto::from).toList();
    }
}
