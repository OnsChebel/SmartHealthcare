package com.healthcare.rest.controller;

import com.healthcare.rest.config.AccessGuard;
import com.healthcare.rest.dto.Dtos.*;
import com.healthcare.rest.dto.PatientUpdateRequest;
import com.healthcare.rest.dto.RendezVousRequest;
import com.healthcare.rest.dto.RendezVousUpdateRequest;
import com.healthcare.rest.service.PortailPatientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * API REST du portail patient. Ressources : /creneaux, /rendez-vous, /patients, /patients/{id}/ordonnances.
 * Les en-têtes X-User-Id / X-User-Role sont ajoutés par l'API Gateway après vérification du JWT.
 */
@RestController
@RequestMapping(value = "/api/rest", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Portail patient", description = "Créneaux, rendez-vous, profil et ordonnances")
public class PatientPortalController {

    private static final String H_ROLE = "X-User-Role";
    private static final String H_USER = "X-User-Id";

    private final PortailPatientService service;

    public PatientPortalController(PortailPatientService service) {
        this.service = service;
    }

    // ------------------------------------------------------------------ créneaux

    @GetMapping("/creneaux")
    @Operation(summary = "Lister les créneaux disponibles", description = "Filtre optionnel par spécialité")
    public List<CreneauDto> getCreneaux(@RequestParam(required = false) String specialite) {
        return service.creneauxDisponibles(specialite).stream().map(CreneauDto::from).toList();
    }

    // ------------------------------------------------------------------ rendez-vous

    @GetMapping("/rendez-vous")
    @Operation(summary = "Rendez-vous d'un patient")
    @ApiResponse(responseCode = "200", description = "Liste (éventuellement vide)")
    @ApiResponse(responseCode = "403", description = "Un patient ne peut voir que ses rendez-vous")
    @ApiResponse(responseCode = "404", description = "Patient inconnu")
    public List<RendezVousDto> getRendezVous(@RequestParam String patientId,
                                             @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                             @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(patientId, role, user);
        return service.rendezVousDuPatient(patientId).stream().map(RendezVousDto::from).toList();
    }

    @GetMapping("/rendez-vous/{id}")
    @Operation(summary = "Détail d'un rendez-vous")
    @ApiResponse(responseCode = "404", description = "Rendez-vous inconnu")
    public RendezVousDto getRendezVousParId(@PathVariable String id,
                                            @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                            @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        RendezVousDto rdv = RendezVousDto.from(service.rendezVous(id));
        AccessGuard.verifierProprietaire(rdv.patientId(), role, user);
        return rdv;
    }

    @PostMapping(value = "/rendez-vous", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Réserver un rendez-vous sur un créneau disponible")
    @ApiResponse(responseCode = "201", description = "Rendez-vous créé (en-tête Location)")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    @ApiResponse(responseCode = "404", description = "Patient ou créneau inconnu")
    @ApiResponse(responseCode = "409", description = "Créneau déjà réservé")
    public ResponseEntity<RendezVousDto> creerRendezVous(@Valid @RequestBody RendezVousRequest request,
                                                         @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                                         @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(request.patientId(), role, user);
        RendezVousDto rdv = RendezVousDto.from(service.reserver(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(rdv.id()).toUri();
        return ResponseEntity.created(location).body(rdv);
    }

    @PutMapping(value = "/rendez-vous/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Déplacer un rendez-vous vers un autre créneau")
    @ApiResponse(responseCode = "200", description = "Rendez-vous modifié (statut MODIFIE)")
    @ApiResponse(responseCode = "404", description = "Rendez-vous ou créneau inconnu")
    @ApiResponse(responseCode = "409", description = "Créneau indisponible ou rendez-vous annulé")
    public RendezVousDto modifierRendezVous(@PathVariable String id, @Valid @RequestBody RendezVousUpdateRequest request,
                                            @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                            @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(service.rendezVous(id).getPatientId(), role, user);
        return RendezVousDto.from(service.deplacer(id, request));
    }

    @DeleteMapping("/rendez-vous/{id}")
    @Operation(summary = "Annuler un rendez-vous", description = "Le rendez-vous passe au statut ANNULE et le créneau est libéré")
    @ApiResponse(responseCode = "204", description = "Annulé")
    @ApiResponse(responseCode = "404", description = "Rendez-vous inconnu")
    public ResponseEntity<Void> annulerRendezVous(@PathVariable String id,
                                                  @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                                  @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(service.rendezVous(id).getPatientId(), role, user);
        service.annuler(id);
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------ patients

    @GetMapping("/patients")
    @Operation(summary = "Lister les patients (médecin / admin)")
    @ApiResponse(responseCode = "403", description = "Interdit aux patients")
    public List<PatientDto> getPatients(@Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role) {
        if ("PATIENT".equals(role)) {
            throw new com.healthcare.rest.exception.AccesRefuseException("Liste réservée au personnel soignant");
        }
        return service.listerPatients().stream().map(PatientDto::from).toList();
    }

    @GetMapping("/patients/{patientId}")
    @Operation(summary = "Profil d'un patient")
    @ApiResponse(responseCode = "404", description = "Patient inconnu")
    public PatientDto getProfil(@PathVariable String patientId,
                                @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(patientId, role, user);
        return PatientDto.from(service.patient(patientId));
    }

    @PutMapping(value = "/patients/{patientId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Mettre à jour les coordonnées du patient")
    @ApiResponse(responseCode = "400", description = "Données invalides")
    @ApiResponse(responseCode = "404", description = "Patient inconnu")
    public PatientDto updateProfil(@PathVariable String patientId, @Valid @RequestBody PatientUpdateRequest request,
                                   @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                   @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(patientId, role, user);
        return PatientDto.from(service.mettreAJourCoordonnees(patientId, request));
    }

    @GetMapping("/patients/{patientId}/ordonnances")
    @Operation(summary = "Historique des ordonnances / prescriptions")
    @ApiResponse(responseCode = "404", description = "Patient inconnu")
    public List<OrdonnanceDto> getOrdonnances(@PathVariable String patientId,
                                              @Parameter(hidden = true) @RequestHeader(value = H_ROLE, required = false) String role,
                                              @Parameter(hidden = true) @RequestHeader(value = H_USER, required = false) String user) {
        AccessGuard.verifierProprietaire(patientId, role, user);
        return service.ordonnances(patientId).stream().map(OrdonnanceDto::from).toList();
    }
}
