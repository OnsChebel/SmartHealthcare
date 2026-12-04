package com.healthcare.telemetry.domain;

import com.google.protobuf.Timestamp;
import com.healthcare.telemetry.grpc.MedicalAlert;
import com.healthcare.telemetry.grpc.Priorite;
import com.healthcare.telemetry.grpc.TelemetryAck;
import com.healthcare.telemetry.grpc.VitalSignReading;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Centrale de surveillance : valide chaque mesure, mémorise les dernières constantes,
 * détecte / priorise les alertes, supprime les doublons et diffuse les alertes aux abonnés.
 */
@Service
public class TelemetryProcessor {

    private static final Logger log = LoggerFactory.getLogger(TelemetryProcessor.class);
    private static final int HISTORIQUE_MAX = 200;

    private final AlertBroadcaster broadcaster;
    private final Duration antiDoublon;

    private final Map<String, VitalSignReading> dernieresMesures = new ConcurrentHashMap<>();
    private final Deque<MedicalAlert> alertes = new ConcurrentLinkedDeque<>();
    private final Map<String, MedicalAlert> derniereAlerteParPatient = new ConcurrentHashMap<>();

    private final AtomicLong mesuresRecues = new AtomicLong();
    private final AtomicLong mesuresRejetees = new AtomicLong();
    private final AtomicLong alertesSupprimees = new AtomicLong();

    public TelemetryProcessor(AlertBroadcaster broadcaster,
                              @Value("${telemetrie.anti-doublon-secondes:30}") long antiDoublonSecondes) {
        this.broadcaster = broadcaster;
        this.antiDoublon = Duration.ofSeconds(antiDoublonSecondes);
    }

    public TelemetryAck traiter(VitalSignReading brute) {
        mesuresRecues.incrementAndGet();
        VitalSignReading mesure = brute.hasHorodatage() ? brute
                : brute.toBuilder().setHorodatage(maintenant()).build();

        List<String> erreurs = VitalsValidator.valider(mesure);
        if (!erreurs.isEmpty()) {
            mesuresRejetees.incrementAndGet();
            log.warn("[gRPC] Mesure rejetée ({}) : {}", mesure.getPatientId(), erreurs);
            return TelemetryAck.newBuilder().setPatientId(mesure.getPatientId()).setValide(false)
                    .addAllErreurs(erreurs).build();
        }

        dernieresMesures.put(mesure.getPatientId(), mesure);
        AlertEvaluation eval = AlertEngine.evaluer(mesure);
        TelemetryAck.Builder ack = TelemetryAck.newBuilder().setPatientId(mesure.getPatientId()).setValide(true);
        if (!eval.alerteNecessaire()) {
            return ack.build();
        }

        MedicalAlert alerte = MedicalAlert.newBuilder()
                .setAlerteId("ALT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .setPatientId(mesure.getPatientId())
                .addAllTypes(eval.types())
                .setPriorite(eval.priorite())
                .setScoreRisque(eval.score())
                .setDescription(eval.description())
                .setMesure(mesure)
                .setHorodatage(maintenant())
                .build();

        if (estDoublon(alerte)) {
            alertesSupprimees.incrementAndGet();
            return ack.build();
        }
        enregistrer(alerte);
        log.warn("[gRPC] ALERTE {} {} patient={} score={} types={}", alerte.getAlerteId(), alerte.getPriorite(),
                alerte.getPatientId(), alerte.getScoreRisque(), alerte.getTypesList());
        broadcaster.diffuser(alerte);
        return ack.setAlerteGeneree(true).setAlerte(alerte).build();
    }

    /** Doublon = même patient, mêmes types, priorité non supérieure, dans la fenêtre anti-doublon. */
    private boolean estDoublon(MedicalAlert nouvelle) {
        MedicalAlert precedente = derniereAlerteParPatient.get(nouvelle.getPatientId());
        if (precedente == null) {
            return false;
        }
        long ecart = nouvelle.getHorodatage().getSeconds() - precedente.getHorodatage().getSeconds();
        return ecart < antiDoublon.toSeconds()
                && new HashSet<>(precedente.getTypesList()).equals(new HashSet<>(nouvelle.getTypesList()))
                && nouvelle.getPriorite().getNumber() <= precedente.getPriorite().getNumber();
    }

    private void enregistrer(MedicalAlert alerte) {
        derniereAlerteParPatient.put(alerte.getPatientId(), alerte);
        alertes.addFirst(alerte);
        while (alertes.size() > HISTORIQUE_MAX) {
            alertes.pollLast();
        }
    }

    public Optional<VitalSignReading> derniereMesure(String patientId) {
        return Optional.ofNullable(dernieresMesures.get(patientId));
    }

    public List<MedicalAlert> alertesRecentes(String patientId, int limite) {
        int max = limite <= 0 ? 10 : limite;
        return alertes.stream()
                .filter(a -> patientId == null || patientId.isBlank() || a.getPatientId().equals(patientId))
                .limit(max)
                .toList();
    }

    public Map<String, Object> statistiques() {
        Map<String, Long> parPriorite = new LinkedHashMap<>();
        for (Priorite p : List.of(Priorite.CRITIQUE, Priorite.HAUTE, Priorite.MOYENNE, Priorite.BASSE)) {
            parPriorite.put(p.name(), alertes.stream().filter(a -> a.getPriorite() == p).count());
        }
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("mesuresRecues", mesuresRecues.get());
        stats.put("mesuresRejetees", mesuresRejetees.get());
        stats.put("alertesEmises", (long) alertes.size());
        stats.put("alertesDoublonsSupprimees", alertesSupprimees.get());
        stats.put("alertesParPriorite", parPriorite);
        stats.put("patientsSurveilles", dernieresMesures.size());
        stats.put("abonnesTempsReel", broadcaster.nombreAbonnes());
        return stats;
    }

    private static Timestamp maintenant() {
        Instant now = Instant.now();
        return Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()).build();
    }
}
