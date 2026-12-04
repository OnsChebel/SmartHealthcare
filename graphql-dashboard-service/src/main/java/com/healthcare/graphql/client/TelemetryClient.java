package com.healthcare.graphql.client;

import com.healthcare.telemetry.grpc.MedicalAlert;
import com.healthcare.telemetry.grpc.PatientRequest;
import com.healthcare.telemetry.grpc.TelemetryServiceGrpc;
import com.healthcare.telemetry.grpc.VitalSignReading;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/** Consommateur gRPC (appels UNARY avec stub bloquant + deadline de 2 s, comme dans le cours). */
@Component
public class TelemetryClient {

    private final ManagedChannel channel;
    private final TelemetryServiceGrpc.TelemetryServiceBlockingStub stub;

    public TelemetryClient(@Value("${services.telemetry.host}") String host,
                           @Value("${services.telemetry.port}") int port) {
        this.channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        this.stub = TelemetryServiceGrpc.newBlockingStub(channel);
    }

    /** @return dernière mesure, ou null si aucune mesure n'a encore été reçue (NOT_FOUND) */
    public VitalSignReading dernieresConstantes(String patientId) {
        try {
            return stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                    .getLatestVitals(PatientRequest.newBuilder().setPatientId(patientId).build());
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                return null;
            }
            throw new ServiceIndisponibleException("gRPC télémétrie", e.getStatus().toString(), e);
        }
    }

    /** patientId vide = toutes les alertes récentes. */
    public List<MedicalAlert> alertesRecentes(String patientId, int limite) {
        try {
            return stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                    .getRecentAlerts(PatientRequest.newBuilder().setPatientId(patientId == null ? "" : patientId)
                            .setLimite(limite).build())
                    .getAlertesList();
        } catch (StatusRuntimeException e) {
            throw new ServiceIndisponibleException("gRPC télémétrie", e.getStatus().toString(), e);
        }
    }

    @PreDestroy
    public void fermer() {
        channel.shutdownNow();
    }
}
