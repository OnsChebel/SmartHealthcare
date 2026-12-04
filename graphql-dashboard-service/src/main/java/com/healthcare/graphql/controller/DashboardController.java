package com.healthcare.graphql.controller;

import com.healthcare.graphql.client.RestPortalClient;
import com.healthcare.graphql.client.SoapInsuranceClient;
import com.healthcare.graphql.client.TelemetryClient;
import com.healthcare.graphql.model.Types.*;
import com.healthcare.graphql.service.DashboardStore;
import com.healthcare.soap.insurance.DossierPatient;
import com.healthcare.telemetry.grpc.MedicalAlert;
import com.healthcare.telemetry.grpc.TypeAlerte;
import com.healthcare.telemetry.grpc.VitalSignReading;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.List;

/**
 * Résolveurs GraphQL (même style que le TP : @QueryMapping, @MutationMapping, @SchemaMapping).
 * Chaque champ "distant" n'est résolu QUE s'il est demandé par le client :
 * une requête qui ne demande pas "couverture" n'appelle jamais le service SOAP.
 */
@Controller
public class DashboardController {

    private final DashboardStore store;
    private final RestPortalClient rest;
    private final SoapInsuranceClient soap;
    private final TelemetryClient telemetry;

    public DashboardController(DashboardStore store, RestPortalClient rest, SoapInsuranceClient soap,
                               TelemetryClient telemetry) {
        this.store = store;
        this.rest = rest;
        this.soap = soap;
        this.telemetry = telemetry;
    }

    // ================================================================ Query

    @QueryMapping
    public PatientDossier patientDashboard(@Argument String patientId) {
        return store.dossier(patientId);
    }

    @QueryMapping
    public List<PatientDossier> filtrerPatients(@Argument String serviceHospitalier, @Argument String pathologie,
                                                @Argument NiveauRisque niveauRisque) {
        return store.filtrer(serviceHospitalier, pathologie, niveauRisque);
    }

    @QueryMapping
    public List<ActeSoin> historiqueSoinsPatient(@Argument String patientId) {
        store.dossier(patientId);
        return soap.historique(patientId).stream()
                .map(f -> new ActeSoin(f.getNumeroFeuille(), f.getDateActe().toString(),
                        "Acte coté " + f.getLettreCleActe().value(), f.getLettreCleActe().value(),
                        f.getMontant().doubleValue(), f.getPartRemboursee().doubleValue()))
                .toList();
    }

    @QueryMapping
    public List<FicheInterventionUrgence> interventionsUrgence(@Argument String patientId,
                                                               @Argument StatutAdministratif statutAdministratif) {
        return store.fiches(patientId, statutAdministratif);
    }

    @QueryMapping
    public Indicateurs indicateurs() {
        return store.indicateurs();
    }

    // ================================================================ Mutation

    @MutationMapping
    public FicheInterventionUrgence enregistrerInterventionUrgence(@Argument InterventionUrgenceInput input) {
        return store.enregistrer(input);
    }

    @MutationMapping
    public PatientDossier mettreAJourNiveauRisque(@Argument String patientId, @Argument NiveauRisque niveauRisque) {
        return store.changerNiveau(patientId, niveauRisque);
    }

    // ================================================================ Champs de PatientDossier

    @SchemaMapping(typeName = "PatientDossier")
    public String nomComplet(PatientDossier dossier) {
        RestPortalClient.PatientProfil p = rest.profil(dossier.patientId());
        return p == null ? null : p.prenom() + " " + p.nom();
    }

    @SchemaMapping(typeName = "PatientDossier")
    public ConstantesVitales dernieresConstantes(PatientDossier dossier) {
        VitalSignReading r = telemetry.dernieresConstantes(dossier.patientId());
        if (r == null) {
            return null;
        }
        return new ConstantesVitales(r.getFrequenceCardiaque(), r.getSaturationOxygene(), r.getTemperature(),
                r.getTensionSystolique(), r.getFrequenceRespiratoire(), r.getChuteDetectee(),
                Instant.ofEpochSecond(r.getHorodatage().getSeconds(), r.getHorodatage().getNanos()).toString());
    }

    @SchemaMapping(typeName = "PatientDossier")
    public List<AlerteMedicale> alertesRecentes(PatientDossier dossier, @Argument Integer limite) {
        return telemetry.alertesRecentes(dossier.patientId(), limite == null ? 5 : limite).stream()
                .map(DashboardController::versAlerte).toList();
    }

    @SchemaMapping(typeName = "PatientDossier")
    public List<String> traitementEnCours(PatientDossier dossier) {
        return rest.ordonnances(dossier.patientId()).stream()
                .filter(RestPortalClient.Ordonnance::active)
                .flatMap(o -> o.medicaments().stream())
                .toList();
    }

    @SchemaMapping(typeName = "PatientDossier")
    public Couverture couverture(PatientDossier dossier) {
        DossierPatient d = soap.dossier(dossier.patientId());
        if (d == null) {
            return new Couverture(StatutAdministratif.INCONNU, null, null, null, null, List.of());
        }
        return new Couverture(StatutAdministratif.valueOf(d.getStatutCouverture().value()), d.getRegime().value(),
                d.getCodeVignetteCNAM(), d.getDateFinValidite().toString(), d.getGroupeSanguin(),
                List.copyOf(d.getAllergies()));
    }

    @SchemaMapping(typeName = "PatientDossier")
    public List<FicheInterventionUrgence> interventions(PatientDossier dossier) {
        return store.fiches(dossier.patientId(), null);
    }

    // ================================================================ Relations

    @SchemaMapping(typeName = "FicheInterventionUrgence")
    public PatientDossier patient(FicheInterventionUrgence fiche) {
        return store.dossierOptionnel(fiche.patientId()).orElse(null);
    }

    @SchemaMapping(typeName = "Indicateurs")
    public Integer alertesCritiquesRecentes(Indicateurs indicateurs) {
        return (int) telemetry.alertesRecentes("", 50).stream()
                .filter(a -> a.getPriorite() == com.healthcare.telemetry.grpc.Priorite.CRITIQUE)
                .count();
    }

    private static AlerteMedicale versAlerte(MedicalAlert a) {
        return new AlerteMedicale(a.getAlerteId(), a.getTypesList().stream().map(TypeAlerte::name).toList(),
                Priorite.valueOf(a.getPriorite().name()), a.getScoreRisque(), a.getDescription(),
                Instant.ofEpochSecond(a.getHorodatage().getSeconds(), a.getHorodatage().getNanos()).toString());
    }
}
