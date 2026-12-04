package com.healthcare.graphql.client;

import com.healthcare.soap.insurance.ConsulterDossierPatientRequest;
import com.healthcare.soap.insurance.ConsulterDossierPatientResponse;
import com.healthcare.soap.insurance.ConsulterHistoriqueRequest;
import com.healthcare.soap.insurance.ConsulterHistoriqueResponse;
import com.healthcare.soap.insurance.DossierPatient;
import com.healthcare.soap.insurance.FeuilleSoinCertifiee;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;

import java.time.Duration;
import java.util.List;

/**
 * Consommateur SOAP : les classes de requête/réponse sont GENEREES depuis le XSD du fournisseur
 * (équivalent du proxy wsimport vu en TP) et envoyées avec WebServiceTemplate.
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

    /** @return le dossier, ou null si le patient est inconnu (SOAP Fault PATIENT_INCONNU) */
    public DossierPatient dossier(String patientId) {
        ConsulterDossierPatientRequest req = new ConsulterDossierPatientRequest();
        req.setPatientId(patientId);
        try {
            return ((ConsulterDossierPatientResponse) template.marshalSendAndReceive(req)).getDossier();
        } catch (SoapFaultClientException e) {
            return null;
        } catch (WebServiceIOException e) {
            throw new ServiceIndisponibleException("SOAP", e.getMessage(), e);
        }
    }

    public List<FeuilleSoinCertifiee> historique(String patientId) {
        ConsulterHistoriqueRequest req = new ConsulterHistoriqueRequest();
        req.setPatientId(patientId);
        try {
            return ((ConsulterHistoriqueResponse) template.marshalSendAndReceive(req)).getFeuillesDeSoins();
        } catch (SoapFaultClientException e) {
            return List.of();
        } catch (WebServiceIOException e) {
            throw new ServiceIndisponibleException("SOAP", e.getMessage(), e);
        }
    }
}
