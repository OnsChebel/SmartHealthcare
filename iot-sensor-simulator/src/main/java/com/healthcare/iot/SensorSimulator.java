package com.healthcare.iot;

import com.google.protobuf.Timestamp;
import com.healthcare.telemetry.grpc.TelemetryAck;
import com.healthcare.telemetry.grpc.TelemetryServiceGrpc;
import com.healthcare.telemetry.grpc.VitalSignReading;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;

import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Capteur IoT virtuel (script de simulation demandé par le cahier des charges).
 *
 * Utilisation :
 *   java -jar target/iot-sensor-simulator.jar --patient P001 --scenario MIXTE --nombre 10 --intervalle 1000
 * Scénarios : NORMAL | CRITIQUE | CHUTE | INVALIDE | MIXTE (normal puis dégradation progressive)
 *
 * Comme dans le cours : ManagedChannel + stub ASYNCHRONE (newStub) + StreamObserver.
 * Le streaming est bidirectionnel : on envoie des mesures et on reçoit un accusé pour chacune.
 * Données SIMULEES : ce programme n'est pas un dispositif médical.
 */
public class SensorSimulator {

    public static void main(String[] args) throws InterruptedException {
        Map<String, String> opts = parse(args);
        String host = opts.getOrDefault("host", System.getenv().getOrDefault("GRPC_HOST", "localhost"));
        int port = Integer.parseInt(opts.getOrDefault("port", System.getenv().getOrDefault("GRPC_PORT", "9090")));
        String patient = opts.getOrDefault("patient", "P001");
        String scenario = opts.getOrDefault("scenario", "MIXTE").toUpperCase(Locale.ROOT);
        int nombre = Integer.parseInt(opts.getOrDefault("nombre", "10"));
        long intervalle = Long.parseLong(opts.getOrDefault("intervalle", "1000"));

        System.out.printf("Capteur CARDIO-%s -> %s:%d | scénario %s | %d mesures%n", patient, host, port, scenario, nombre);
        ManagedChannel channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        CountDownLatch fin = new CountDownLatch(1);

        StreamObserver<VitalSignReading> envoi = TelemetryServiceGrpc.newStub(channel).streamVitals(new StreamObserver<>() {
            @Override
            public void onNext(TelemetryAck ack) {
                if (!ack.getValide()) {
                    System.out.println("  <- REJETEE   " + ack.getErreursList());
                } else if (ack.getAlerteGeneree()) {
                    System.out.printf("  <- ALERTE %-8s %s score=%d %s%n", ack.getAlerte().getPriorite(),
                            ack.getAlerte().getAlerteId(), ack.getAlerte().getScoreRisque(), ack.getAlerte().getTypesList());
                } else {
                    System.out.println("  <- OK (constantes enregistrées)");
                }
            }

            @Override
            public void onError(Throwable t) {
                System.err.println("Erreur gRPC : " + t.getMessage());
                fin.countDown();
            }

            @Override
            public void onCompleted() {
                System.out.println("Flux terminé par le serveur.");
                fin.countDown();
            }
        });

        for (int i = 0; i < nombre; i++) {
            VitalSignReading m = mesure(patient, scenario, i, nombre);
            System.out.printf("-> FC=%d SpO2=%d T=%.1f PAS=%d FR=%d chute=%s%n", m.getFrequenceCardiaque(),
                    m.getSaturationOxygene(), m.getTemperature(), m.getTensionSystolique(),
                    m.getFrequenceRespiratoire(), m.getChuteDetectee());
            envoi.onNext(m);
            Thread.sleep(intervalle);
        }
        envoi.onCompleted();
        fin.await(10, TimeUnit.SECONDS);
        channel.shutdown().awaitTermination(5, TimeUnit.SECONDS);
    }

    static VitalSignReading mesure(String patient, String scenario, int i, int total) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Instant now = Instant.now();
        VitalSignReading.Builder b = VitalSignReading.newBuilder().setPatientId(patient).setCapteurId("CARDIO-" + patient)
                .setHorodatage(Timestamp.newBuilder().setSeconds(now.getEpochSecond()).setNanos(now.getNano()));
        String effectif = scenario;
        if ("MIXTE".equals(scenario)) {
            effectif = i < total / 2 ? "NORMAL" : "CRITIQUE";
        }
        switch (effectif) {
            case "CRITIQUE" -> b.setFrequenceCardiaque(135 + rnd.nextInt(25)).setSaturationOxygene(84 + rnd.nextInt(4))
                    .setTemperature(38.4).setTensionSystolique(88 + rnd.nextInt(6)).setFrequenceRespiratoire(27);
            case "CHUTE" -> b.setFrequenceCardiaque(105).setSaturationOxygene(94).setTemperature(36.9)
                    .setTensionSystolique(112).setFrequenceRespiratoire(19).setChuteDetectee(true);
            case "INVALIDE" -> {
                if (i % 2 == 0) {
                    b.setSaturationOxygene(97).setTemperature(36.8);
                } else {
                    b.setPatientId("PATIENT-X").setFrequenceCardiaque(400).setSaturationOxygene(97)
                            .setTemperature(36.8).setTensionSystolique(120).setFrequenceRespiratoire(16);
                }
            }
            default -> b.setFrequenceCardiaque(68 + rnd.nextInt(15)).setSaturationOxygene(96 + rnd.nextInt(4))
                    .setTemperature(36.5 + rnd.nextInt(6) / 10.0).setTensionSystolique(115 + rnd.nextInt(15))
                    .setFrequenceRespiratoire(14 + rnd.nextInt(4));
        }
        return b.build();
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i + 1 < args.length; i += 2) {
            m.put(args[i].replaceFirst("^--", ""), args[i + 1]);
        }
        return m;
    }
}
