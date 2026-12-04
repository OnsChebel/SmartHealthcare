package com.healthcare.orchestrator.resilience;

/** Le service a répondu mais refuse la demande (SOAP Fault client, HTTP 4xx) : inutile de réessayer. */
public class ErreurMetierException extends RuntimeException {
    public ErreurMetierException(String message, Throwable cause) {
        super(message, cause);
    }
}
