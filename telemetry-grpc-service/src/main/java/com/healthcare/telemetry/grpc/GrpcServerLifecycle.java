package com.healthcare.telemetry.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.TimeUnit;

/**
 * Démarre / arrête le serveur gRPC avec l'application Spring (même code que le cours :
 * ServerBuilder.forPort(...).addService(...).build().start()).
 */
@Component
public class GrpcServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GrpcServerLifecycle.class);

    private final TelemetryGrpcService service;
    private final int port;
    private Server server;

    public GrpcServerLifecycle(TelemetryGrpcService service, @Value("${grpc.server.port:9090}") int port) {
        this.service = service;
        this.port = port;
    }

    @Override
    public void start() {
        try {
            server = ServerBuilder.forPort(port).addService(service).build().start();
            log.info("Serveur gRPC démarré sur le port {}", port);
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de démarrer le serveur gRPC sur le port " + port, e);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
            try {
                if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                    server.shutdownNow();
                }
            } catch (InterruptedException e) {
                server.shutdownNow();
                Thread.currentThread().interrupt();
            }
            log.info("Serveur gRPC arrêté");
        }
    }

    @Override
    public boolean isRunning() {
        return server != null && !server.isShutdown();
    }

    /** Port réellement utilisé (utile si grpc.server.port=0 : port aléatoire, en test). */
    public int getPort() {
        return server != null ? server.getPort() : port;
    }
}
