package com.healthcare.soap.endpoint;

import com.healthcare.soap.domain.FeuilleSoin;
import com.healthcare.soap.domain.PatientAssure;
import com.healthcare.soap.domain.ResultatDroits;
import com.healthcare.soap.insurance.*;
import com.healthcare.soap.service.InsuranceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import java.time.LocalDate;

/**
 * Endpoint SOAP (document/literal). Il ne contient AUCUNE règle métier :
 * il convertit les messages XML (classes JAXB générées depuis le XSD) vers le service métier et inversement.
 * Les requêtes sont validées contre le XSD par le PayloadValidatingInterceptor (voir WebServiceConfig).
 */
@Endpoint
public class InsuranceEndpoint {

    public static final String NAMESPACE_URI = "http://healthcare.com/soap/insurance";
    private static final Logger log = LoggerFactory.getLogger(InsuranceEndpoint.class);

    private final InsuranceService service;
    private final DatatypeFactory datatypeFactory;

    public InsuranceEndpoint(InsuranceService service) throws DatatypeConfigurationException {
        this.service = service;
        this.datatypeFactory = DatatypeFactory.newInstance();
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "verifierDroitsCNAMRequest")
    @ResponsePayload
    public VerifierDroitsCNAMResponse verifierDroits(@RequestPayload VerifierDroitsCNAMRequest request) {
        log.info("[SOAP] verifierDroitsCNAM patient={} acte={}", request.getPatientId(), request.getLettreCleActe());
        ResultatDroits r = service.verifierDroits(request.getPatientId(), request.getCodeVignetteCNAM(),
                request.getLettreCleActe().value());

        VerifierDroitsCNAMResponse response = new VerifierDroitsCNAMResponse();
        response.setEstEligible(r.eligible());
        response.setStatutCouverture(StatutCouverture.fromValue(r.statutCouverture()));
        response.setTauxRemboursement(r.tauxRemboursement());
        response.setRegime(Regime.fromValue(r.regime()));
        response.setMessage(r.message());
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "emettreFeuilleDeSoinsRequest")
    @ResponsePayload
    public EmettreFeuilleDeSoinsResponse emettreFeuille(@RequestPayload EmettreFeuilleDeSoinsRequest request) {
        log.info("[SOAP] emettreFeuilleDeSoins patient={} acte={} montant={}", request.getPatientId(),
                request.getLettreCleActe(), request.getMontantTotal());
        FeuilleSoin f = service.emettreFeuille(request.getPatientId(), request.getCodeVignetteCNAM(),
                request.getLettreCleActe().value(), request.getMontantTotal());

        EmettreFeuilleDeSoinsResponse response = new EmettreFeuilleDeSoinsResponse();
        response.setNumeroFeuilleCertifiee(f.numeroFeuille());
        response.setPartRemboursee(f.partRemboursee());
        response.setTauxApplique(f.tauxApplique());
        response.setStatutValidation(f.statutValidation());
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "consulterHistoriqueRequest")
    @ResponsePayload
    public ConsulterHistoriqueResponse consulterHistorique(@RequestPayload ConsulterHistoriqueRequest request) {
        log.info("[SOAP] consulterHistorique patient={}", request.getPatientId());
        ConsulterHistoriqueResponse response = new ConsulterHistoriqueResponse();
        for (FeuilleSoin f : service.historique(request.getPatientId())) {
            FeuilleSoinCertifiee xml = new FeuilleSoinCertifiee();
            xml.setNumeroFeuille(f.numeroFeuille());
            xml.setLettreCleActe(LettreCleActe.fromValue(f.lettreCleActe()));
            xml.setMontant(f.montant());
            xml.setPartRemboursee(f.partRemboursee());
            xml.setDateActe(toXml(f.dateActe()));
            response.getFeuillesDeSoins().add(xml);
        }
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "comparerGarantiesRequest")
    @ResponsePayload
    public ComparerGarantiesResponse comparerGaranties(@RequestPayload ComparerGarantiesRequest request) {
        String a = request.getRegimeA().value();
        String b = request.getRegimeB().value();
        String acte = request.getLettreCleActe().value();
        ComparerGarantiesResponse response = new ComparerGarantiesResponse();
        response.setTauxRegimeA(InsuranceService.tauxPour(a, acte));
        response.setTauxRegimeB(InsuranceService.tauxPour(b, acte));
        response.setRecommandation(service.recommandation(a, b, acte));
        return response;
    }

    @PayloadRoot(namespace = NAMESPACE_URI, localPart = "consulterDossierPatientRequest")
    @ResponsePayload
    public ConsulterDossierPatientResponse consulterDossierPatient(@RequestPayload ConsulterDossierPatientRequest request) {
        log.info("[SOAP] consulterDossierPatient patient={}", request.getPatientId());
        PatientAssure p = service.consulterDossier("consulterDossierPatient", request.getPatientId());

        DossierPatient dossier = new DossierPatient();
        dossier.setPatientId(p.patientId());
        dossier.setNom(p.nom());
        dossier.setPrenom(p.prenom());
        dossier.setDateNaissance(toXml(p.dateNaissance()));
        dossier.setGroupeSanguin(p.groupeSanguin());
        dossier.getAllergies().addAll(p.allergies());
        dossier.getAntecedents().addAll(p.antecedents());
        dossier.setCodeVignetteCNAM(p.codeVignetteCNAM());
        dossier.setRegime(Regime.fromValue(p.regime()));
        dossier.setDateFinValidite(toXml(p.dateFinValidite()));
        dossier.setStatutCouverture(StatutCouverture.fromValue(service.statutCouverture(p)));

        ConsulterDossierPatientResponse response = new ConsulterDossierPatientResponse();
        response.setDossier(dossier);
        return response;
    }

    private XMLGregorianCalendar toXml(LocalDate date) {
        return datatypeFactory.newXMLGregorianCalendar(date.toString());
    }
}
