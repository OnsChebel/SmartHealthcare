package com.healthcare.telemetry.web;

import com.healthcare.telemetry.grpc.GrpcServerLifecycle;
import com.healthcare.telemetry.grpc.TelemetryAck;
import com.healthcare.telemetry.grpc.TelemetryServiceGrpc;
import com.healthcare.telemetry.grpc.VitalSignReading;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Capteur IoT virtuel "embarqué" pour piloter la démo depuis le client Web.
 * Il passe par le VRAI protocole gRPC (stub asynchrone + streaming bidirectionnel), exactement
 * comme le simulateur en ligne de commande (module iot-sensor-simulator).
 */
@Service
public class SimulationService {

    private final GrpcServerLifecycle grpcServer;

    public SimulationService(GrpcServerLifecycle grpcServer) {
        this.grpcServer = grpcServer;
    }

    public Views.SimulationResult simuler(Views.SimulationRequest req) throws InterruptedException {
        String scenario = req.scenario() == null ? "NORMAL" : req.scenario().toUpperCase(Locale.ROOT);
        int nombre = req.nombre() == null ? 5 : Math.max(1, Math.min(req.nombre(), 50));
        String patientId = req.patientId() == null ? "P001" : req.patientId();

        ManagedChannel channel = ManagedChannelBuilder.forAddress("localhost", grpcServer.getPort())
                .usePlaintext().build();
        List<TelemetryAck> acks = Collections.synchronizedList(new ArrayList<>());
        List<String> erreursTransport = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch fin = new CountDownLatch(1);
        try {
            StreamObserver<VitalSignReading> envoi = TelemetryServiceGrpc.newStub(channel)
                    .streamVitals(new StreamObserver<>() {
                        @Override
                        public void onNext(TelemetryAck ack) {
                            acks.add(ack);
                        }

                        @Override
                        public void onError(Throwable t) {
                            erreursTransport.add(t.getMessage());
                            fin.countDown();
                        }

                        @Override
                        public void onCompleted() {
                            fin.countDown();
                        }
                    });
            for (int i = 0; i < nombre; i++) {
                envoi.onNext(ReadingFactory.mesure(patientId, scenario, i));
                Thread.sleep(150);
            }
            envoi.onCompleted();
            fin.await(10, TimeUnit.SECONDS);
        } finally {
            channel.shutdownNow();
        }

        List<Views.AlerteView> alertes = acks.stream().filter(TelemetryAck::getAlerteGeneree)
                .map(a -> Views.AlerteView.from(a.getAlerte())).toList();
        List<String> erreurs = new ArrayList<>(erreursTransport);
        acks.stream().filter(a -> !a.getValide()).forEach(a -> erreurs.addAll(a.getErreursList()));
        int valides = (int) acks.stream().filter(TelemetryAck::getValide).count();
        return new Views.SimulationResult(patientId, scenario, nombre, valides, acks.size() - valides, alertes, erreurs);
    }
}
