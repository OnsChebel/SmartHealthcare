package com.healthcare.telemetry.grpc;

import com.healthcare.telemetry.domain.AlertBroadcaster;
import com.healthcare.telemetry.domain.TelemetryProcessor;
import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Implémentation du service gRPC défini dans telemetry.proto.
 * Comme dans le cours : la classe hérite de la classe générée TelemetryServiceGrpc.TelemetryServiceImplBase
 * et utilise des StreamObserver (onNext / onError / onCompleted).
 */
@Component
public class TelemetryGrpcService extends TelemetryServiceGrpc.TelemetryServiceImplBase {

    private static final Logger log = LoggerFactory.getLogger(TelemetryGrpcService.class);
    private static final Pattern PATIENT_ID = Pattern.compile("P\\d{3}");

    private final TelemetryProcessor processor;
    private final AlertBroadcaster broadcaster;

    public TelemetryGrpcService(TelemetryProcessor processor, AlertBroadcaster broadcaster) {
        this.processor = processor;
        this.broadcaster = broadcaster;
    }

    /** Streaming bidirectionnel : une réponse (accusé) par mesure reçue ; le flux reste ouvert. */
    @Override
    public StreamObserver<VitalSignReading> streamVitals(StreamObserver<TelemetryAck> responseObserver) {
        log.info("[gRPC] Nouveau flux capteur ouvert");
        return new StreamObserver<>() {
            private int compteur;

            @Override
            public void onNext(VitalSignReading mesure) {
                compteur++;
                TelemetryAck ack = processor.traiter(mesure);
                synchronized (responseObserver) {
                    responseObserver.onNext(ack);
                }
            }

            @Override
            public void onError(Throwable t) {
                log.warn("[gRPC] Flux capteur interrompu après {} mesure(s) : {}", compteur, Status.fromThrowable(t));
            }

            @Override
            public void onCompleted() {
                log.info("[gRPC] Flux capteur terminé ({} mesure(s))", compteur);
                synchronized (responseObserver) {
                    responseObserver.onCompleted();
                }
            }
        };
    }

    /** Streaming serveur : le flux reste ouvert et reçoit chaque nouvelle alerte. */
    @Override
    public void subscribeAlerts(AlertSubscription request, StreamObserver<MedicalAlert> responseObserver) {
        ServerCallStreamObserver<MedicalAlert> flux = (ServerCallStreamObserver<MedicalAlert>) responseObserver;
        Priorite min = request.getPrioriteMinimale() == Priorite.UNRECOGNIZED
                ? Priorite.PRIORITE_INCONNUE : request.getPrioriteMinimale();
        String nom = request.getAbonne().isBlank() ? "anonyme" : request.getAbonne();
        broadcaster.abonner(nom, min, flux);
        // pas de onCompleted() : l'abonnement dure jusqu'à la déconnexion du client
    }

    @Override
    public void getLatestVitals(PatientRequest request, StreamObserver<VitalSignReading> responseObserver) {
        if (!PATIENT_ID.matcher(request.getPatientId()).matches()) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription("patient_id invalide : " + request.getPatientId()).asRuntimeException());
            return;
        }
        processor.derniereMesure(request.getPatientId()).ifPresentOrElse(
                mesure -> {
                    responseObserver.onNext(mesure);
                    responseObserver.onCompleted();
                },
                () -> responseObserver.onError(Status.NOT_FOUND
                        .withDescription("Aucune mesure reçue pour " + request.getPatientId()).asRuntimeException()));
    }

    @Override
    public void getRecentAlerts(PatientRequest request, StreamObserver<AlertList> responseObserver) {
        if (!request.getPatientId().isBlank() && !PATIENT_ID.matcher(request.getPatientId()).matches()) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription("patient_id invalide : " + request.getPatientId()).asRuntimeException());
            return;
        }
        responseObserver.onNext(AlertList.newBuilder()
                .addAllAlertes(processor.alertesRecentes(request.getPatientId(), request.getLimite()))
                .build());
        responseObserver.onCompleted();
    }
}
