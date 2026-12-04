package com.healthcare.soap.config;

import com.healthcare.soap.endpoint.InsuranceEndpoint;
import com.healthcare.soap.exception.SoapBusinessException;
import com.healthcare.soap.insurance.ServiceFaultType;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;
import org.springframework.ws.soap.SoapFault;
import org.springframework.ws.soap.SoapFaultDetail;
import org.springframework.ws.soap.server.endpoint.SoapFaultMappingExceptionResolver;

import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.namespace.QName;
import java.time.ZonedDateTime;
import java.util.GregorianCalendar;
import java.util.Properties;

/**
 * Transforme une {@link SoapBusinessException} en SOAP Fault :
 * <pre>
 * &lt;soap:Fault&gt;
 *   &lt;faultcode&gt;soap:Client&lt;/faultcode&gt;
 *   &lt;faultstring&gt;Aucun dossier patient pour l'identifiant P999&lt;/faultstring&gt;
 *   &lt;detail&gt;
 *     &lt;ns2:consulterDossierPatientFault&gt;
 *        &lt;ns2:code&gt;PATIENT_INCONNU&lt;/ns2:code&gt; ...
 * </pre>
 * Le détail respecte l'élément "{operation}Fault" déclaré dans le XSD, donc dans le WSDL (wsdl:fault).
 */
public class BusinessFaultResolver extends SoapFaultMappingExceptionResolver {

    private final JAXBContext jaxbContext;
    private final DatatypeFactory datatypeFactory;

    public BusinessFaultResolver() {
        try {
            this.jaxbContext = JAXBContext.newInstance(ServiceFaultType.class);
            this.datatypeFactory = DatatypeFactory.newInstance();
        } catch (JAXBException | DatatypeConfigurationException e) {
            throw new IllegalStateException("Initialisation du résolveur de SOAP Fault impossible", e);
        }
        Properties mappings = new Properties();
        // faultcode CLIENT : l'erreur vient des données envoyées par le consommateur.
        mappings.setProperty(SoapBusinessException.class.getName(), "CLIENT");
        setExceptionMappings(mappings);
    }

    @Override
    protected void customizeFault(Object endpoint, Exception ex, SoapFault fault) {
        if (!(ex instanceof SoapBusinessException business)) {
            return;
        }
        ServiceFaultType detailContent = new ServiceFaultType();
        detailContent.setCode(business.getCode());
        detailContent.setMessage(business.getMessage());
        detailContent.setHorodatage(datatypeFactory.newXMLGregorianCalendar(GregorianCalendar.from(ZonedDateTime.now())));

        QName elementName = new QName(InsuranceEndpoint.NAMESPACE_URI, business.getOperation() + "Fault");
        JAXBElement<ServiceFaultType> element = new JAXBElement<>(elementName, ServiceFaultType.class, detailContent);
        try {
            SoapFaultDetail detail = fault.addFaultDetail();
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.marshal(element, detail.getResult());
        } catch (JAXBException e) {
            throw new IllegalStateException("Impossible d'écrire le détail du SOAP Fault", e);
        }
    }
}
