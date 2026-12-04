package com.healthcare.orchestrator.resilience;

/** Panne TECHNIQUE (timeout, connexion refusée, circuit ouvert) : on peut réessayer / dégrader. */
public class ServiceIndisponibleException extends RuntimeException {
    public ServiceIndisponibleException(String service, String message, Throwable cause) {
        super(service + " indisponible : " + message, cause);
    }
}
