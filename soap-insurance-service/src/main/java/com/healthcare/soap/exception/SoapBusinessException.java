package com.healthcare.soap.exception;

/**
 * Erreur métier transformée en SOAP Fault (faultcode = Client) par {@link com.healthcare.soap.config.BusinessFaultResolver}.
 * Le détail du fault est l'élément XSD "{operation}Fault" (ex : consulterDossierPatientFault).
 */
public class SoapBusinessException extends RuntimeException {

    private final String code;
    private final String operation;

    public SoapBusinessException(String operation, String code, String message) {
        super(message);
        this.operation = operation;
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public String getOperation() {
        return operation;
    }
}
