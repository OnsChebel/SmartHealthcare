package com.healthcare.telemetry.domain;

import com.healthcare.telemetry.grpc.MedicalAlert;
import com.healthcare.telemetry.grpc.Priorite;
import io.grpc.stub.ServerCallStreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Diffuse les alertes en temps réel à tous les abonnés du RPC SubscribeAlerts (server streaming).
 * Un abonné déconnecté (client fermé, réseau coupé) est retiré automatiquement.
 */
@Component
public class AlertBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(AlertBroadcaster.class);

    private record Abonne(String nom, Priorite prioriteMinimale, ServerCallStreamObserver<MedicalAlert> flux) {
    }

    private final List<Abonne> abonnes = new CopyOnWriteArrayList<>();

    public void abonner(String nom, Priorite prioriteMinimale, ServerCallStreamObserver<MedicalAlert> flux) {
        Abonne abonne = new Abonne(nom, prioriteMinimale, flux);
        flux.setOnCancelHandler(() -> {
            abonnes.remove(abonne);
            log.info("[gRPC] Abonné '{}' déconnecté ({} restant(s))", nom, abonnes.size());
        });
        abonnes.add(abonne);
        log.info("[gRPC] Abonné '{}' inscrit aux alertes >= {}", nom, prioriteMinimale);
    }

    public void diffuser(MedicalAlert alerte) {
        for (Abonne a : abonnes) {
            if (alerte.getPriorite().getNumber() < a.prioriteMinimale().getNumber()) {
                continue;
            }
            try {
                synchronized (a.flux()) { // un StreamObserver n'est pas thread-safe
                    if (!a.flux().isCancelled()) {
                        a.flux().onNext(alerte);
                    }
                }
            } catch (RuntimeException e) {
                log.warn("[gRPC] Envoi impossible à '{}' : {}", a.nom(), e.getMessage());
                abonnes.remove(a);
            }
        }
    }

    public int nombreAbonnes() {
        return abonnes.size();
    }
}
