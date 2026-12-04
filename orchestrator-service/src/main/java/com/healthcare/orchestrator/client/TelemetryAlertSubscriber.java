package com.healthcare.orchestrator.client;

import com.healthcare.orchestrator.workflow.AlerteRecue;
import com.healthcare.orchestrator.workflow.WorkflowEngine;
import com.healthcare.telemetry.grpc.AlertSubscription;
import com.healthcare.telemetry.grpc.MedicalAlert;
import com.healthcare.telemetry.grpc.Priorite;
import com.healthcare.telemetry.grpc.TelemetryServiceGrpc;
import com.healthcare.telemetry.grpc.TypeAlerte;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Étape RECEIVE du processus : l'orchestrateur s'ABONNE au flux d'alertes gRPC (server streaming,
 * stub asynchrone + StreamObserver). En cas de coupure, il se reconnecte automatiquement toutes les 5 s.
 */
@Component
public class TelemetryAlertSubscriber implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(TelemetryAlertSubscriber.class);

    private final WorkflowEngine engine;
    private final boolean actifConfig;
    private final ManagedChannel channel;
    private final ScheduledExecutorService planificateur = Executors.newSingleThreadScheduledExecutor();
    private volatile boolean actif;
    private volatile boolean abonne;
    private volatile String derniereErreur;
    private volatile Instant derniereAlerteRecue;

    public TelemetryAlertSubscriber(WorkflowEngine engine,
                                    @Value("${services.telemetry.host}") String host,
                                    @Value("${services.telemetry.port}") int port,
                                    @Value("${orchestrateur.abonnement-grpc.actif:true}") boolean actifConfig) {
        this.engine = engine;
        this.actifConfig = actifConfig;
        this.channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
    }

    private void sAbonner() {
        if (!actif) {
            return;
        }
        AlertSubscription demande = AlertSubscription.newBuilder()
                .setAbonne("orchestrator-service")
                .setPrioriteMinimale(Priorite.HAUTE) // le workflow d'urgence ne traite que HAUTE et CRITIQUE
                .build();
        abonne = true;
        TelemetryServiceGrpc.newStub(channel).subscribeAlerts(demande, new StreamObserver<>() {
            @Override
            public void onNext(MedicalAlert a) {
                derniereAlerteRecue = Instant.now();
                log.warn("[gRPC] Alerte reçue {} {} patient={}", a.getAlerteId(), a.getPriorite(), a.getPatientId());
                engine.soumettre(new AlerteRecue(a.getAlerteId(), a.getPatientId(),
                        a.getTypesList().stream().map(TypeAlerte::name).toList(), a.getPriorite().name(),
                        a.getScoreRisque(), a.getDescription(), "gRPC", Instant.now()));
            }

            @Override
            public void onError(Throwable t) {
                abonne = false;
                derniereErreur = t.getMessage();
                log.warn("[gRPC] Abonnement perdu ({}) - nouvelle tentative dans 5 s", t.getMessage());
                planifierReconnexion();
            }

            @Override
            public void onCompleted() {
                abonne = false;
                planifierReconnexion();
            }
        });
        log.info("[gRPC] Abonnement aux alertes HAUTE/CRITIQUE demandé");
    }

    private void planifierReconnexion() {
        if (actif) {
            planificateur.schedule(this::sAbonner, 5, TimeUnit.SECONDS);
        }
    }

    public boolean isAbonne() {
        return abonne;
    }

    public String getEtatCanal() {
        return channel.getState(false).name();
    }

    public String getDerniereErreur() {
        return derniereErreur;
    }

    public Instant getDerniereAlerteRecue() {
        return derniereAlerteRecue;
    }

    @Override
    public void start() {
        actif = actifConfig;
        if (actif) {
            sAbonner();
        }
    }

    @Override
    public void stop() {
        actif = false;
        planificateur.shutdownNow();
        channel.shutdownNow();
    }

    @Override
    public boolean isRunning() {
        return actif;
    }
}
