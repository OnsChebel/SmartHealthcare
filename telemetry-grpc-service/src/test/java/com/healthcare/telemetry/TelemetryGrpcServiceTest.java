package com.healthcare.telemetry;

import com.healthcare.telemetry.domain.AlertBroadcaster;
import com.healthcare.telemetry.domain.TelemetryProcessor;
import com.healthcare.telemetry.grpc.*;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests du CONTRAT gRPC avec un serveur en mémoire (in-process) :
 * streaming bidirectionnel, streaming serveur, appels unaires et codes de statut.
 */
class TelemetryGrpcServiceTest {

    private Server server;
    private ManagedChannel channel;

    @BeforeEach
    void setUp() throws Exception {
        AlertBroadcaster broadcaster = new AlertBroadcaster();
        TelemetryProcessor processor = new TelemetryProcessor(broadcaster, 30);
        String nom = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(nom).directExecutor()
                .addService(new TelemetryGrpcService(processor, broadcaster)).build().start();
        channel = InProcessChannelBuilder.forName(nom).directExecutor().build();
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    private static VitalSignReading mesure(String patient, int fc, int spo2) {
        return VitalSignReading.newBuilder().setPatientId(patient).setCapteurId("CARDIO-" + patient)
                .setFrequenceCardiaque(fc).setSaturationOxygene(spo2).setTemperature(37.0)
                .setTensionSystolique(120).setFrequenceRespiratoire(16).build();
    }

    @Test
    void fluxBidirectionnelAvecAbonnementAuxAlertes() throws Exception {
        // 1) l'orchestrateur s'abonne aux alertes HAUTE et CRITIQUE (server streaming)
        List<MedicalAlert> recues = new CopyOnWriteArrayList<>();
        TelemetryServiceGrpc.newStub(channel).subscribeAlerts(
                AlertSubscription.newBuilder().setAbonne("test").setPrioriteMinimale(Priorite.HAUTE).build(),
                new StreamObserver<>() {
                    public void onNext(MedicalAlert a) { recues.add(a); }
                    public void onError(Throwable t) { }
                    public void onCompleted() { }
                });

        // 2) le capteur envoie 3 mesures dont une critique (bidirectional streaming)
        List<TelemetryAck> acks = new CopyOnWriteArrayList<>();
        CountDownLatch fin = new CountDownLatch(1);
        StreamObserver<VitalSignReading> envoi = TelemetryServiceGrpc.newStub(channel).streamVitals(new StreamObserver<>() {
            public void onNext(TelemetryAck ack) { acks.add(ack); }
            public void onError(Throwable t) { fin.countDown(); }
            public void onCompleted() { fin.countDown(); }
        });
        envoi.onNext(mesure("P001", 72, 98));
        envoi.onNext(mesure("P001", 150, 84));
        envoi.onNext(VitalSignReading.newBuilder().setPatientId("XX").build()); // invalide
        envoi.onCompleted();
        assertTrue(fin.await(5, TimeUnit.SECONDS));

        assertEquals(3, acks.size(), "une réponse par mesure");
        assertFalse(acks.get(0).getAlerteGeneree());
        assertTrue(acks.get(1).getAlerteGeneree());
        assertEquals(Priorite.CRITIQUE, acks.get(1).getAlerte().getPriorite());
        assertFalse(acks.get(2).getValide(), "la mesure invalide est rejetée sans couper le flux");

        assertEquals(1, recues.size(), "l'abonné reçoit l'alerte critique en temps réel");
        assertEquals("P001", recues.get(0).getPatientId());

        // 3) appels unaires
        TelemetryServiceGrpc.TelemetryServiceBlockingStub bloquant = TelemetryServiceGrpc.newBlockingStub(channel);
        assertEquals(150, bloquant.getLatestVitals(PatientRequest.newBuilder().setPatientId("P001").build())
                .getFrequenceCardiaque());
        assertEquals(1, bloquant.getRecentAlerts(PatientRequest.newBuilder().setPatientId("P001").build())
                .getAlertesCount());
    }

    @Test
    void codesDeStatutGrpc() {
        TelemetryServiceGrpc.TelemetryServiceBlockingStub bloquant = TelemetryServiceGrpc.newBlockingStub(channel);
        StatusRuntimeException inconnu = assertThrows(StatusRuntimeException.class,
                () -> bloquant.getLatestVitals(PatientRequest.newBuilder().setPatientId("P004").build()));
        assertEquals(Status.Code.NOT_FOUND, inconnu.getStatus().getCode());

        StatusRuntimeException invalide = assertThrows(StatusRuntimeException.class,
                () -> bloquant.getLatestVitals(PatientRequest.newBuilder().setPatientId("abc").build()));
        assertEquals(Status.Code.INVALID_ARGUMENT, invalide.getStatus().getCode());
    }
}
