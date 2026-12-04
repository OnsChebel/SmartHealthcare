package com.healthcare.graphql.client;

/** Une source de données (REST, SOAP ou gRPC) ne répond pas : la réponse GraphQL sera partielle. */
public class ServiceIndisponibleException extends RuntimeException {

    private final String service;

    public ServiceIndisponibleException(String service, String message, Throwable cause) {
        super("Service " + service + " indisponible : " + message, cause);
        this.service = service;
    }

    public String getService() {
        return service;
    }
}
