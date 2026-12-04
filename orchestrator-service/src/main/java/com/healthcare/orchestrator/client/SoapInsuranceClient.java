package com.healthcare.orchestrator.client;

import com.healthcare.orchestrator.resilience.ErreurMetierException;
import com.healthcare.soap.insurance.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Client SOAP de l'orchestrateur. Classes générées depuis le XSD du fournisseur (contract-first),
 * messages envoyés avec WebServiceTemplate. Timeout : 2 s connexion / 3 s lecture.
 */
@Component
public class SoapInsuranceClient {

    private final WebServiceTemplate template;

    public SoapInsuranceClient(@Value("${services.soap.url}") String url) {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath("com.healthcare.soap.insurance");
        HttpUrlConnectionMessageSender sender = new HttpUrlConnectionMessageSender();
        sender.setConnectionTimeout(Duration.ofSeconds(2));
        sender.setReadTimeout(Duration.ofSeconds(3));
        this.template = new WebServiceTemplate(marshaller);
        this.template.setDefaultUri(url);
        this.template.setMessageSender(sender);
    }

    public DossierPatient consulterDossier(String patientId) {
        ConsulterDossierPatientRequest req = new ConsulterDossierPatientRequest();
        req.setPatientId(patientId);
        return ((ConsulterDossierPatientResponse) envoyer(req)).getDossier();
    }

    public VerifierDroitsCNAMResponse verifierDroits(String patientId, String vignette, String lettreCle) {
        VerifierDroitsCNAMRequest req = new VerifierDroitsCNAMRequest();
        req.setPatientId(patientId);
        req.setCodeVignetteCNAM(vignette);
        req.setLettreCleActe(LettreCleActe.fromValue(lettreCle));
        return (VerifierDroitsCNAMResponse) envoyer(req);
    }

    public EmettreFeuilleDeSoinsResponse emettreFeuille(String patientId, String vignette, String lettreCle,
                                                        BigDecimal montant) {
        EmettreFeuilleDeSoinsRequest req = new EmettreFeuilleDeSoinsRequest();
        req.setPatientId(patientId);
        req.setCodeVignetteCNAM(vignette);
        req.setLettreCleActe(LettreCleActe.fromValue(lettreCle));
        req.setMontantTotal(montant);
        return (EmettreFeuilleDeSoinsResponse) envoyer(req);
    }

    private Object envoyer(Object requete) {
        try {
            return template.marshalSendAndReceive(requete);
        } catch (SoapFaultClientException e) {
            throw new ErreurMetierException("SOAP Fault : " + e.getFaultStringOrReason(), e);
        }
    }
}
