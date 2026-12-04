package com.healthcare.soap.config;

import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.EnableWs;
import org.springframework.ws.config.annotation.WsConfigurer;
import org.springframework.ws.server.EndpointInterceptor;
import org.springframework.ws.soap.server.endpoint.interceptor.PayloadValidatingInterceptor;
import org.springframework.ws.transport.http.MessageDispatcherServlet;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

import java.time.Clock;
import java.util.List;

@EnableWs
@Configuration
public class WebServiceConfig implements WsConfigurer {

    @Bean
    public ServletRegistrationBean<MessageDispatcherServlet> messageDispatcherServlet(ApplicationContext context) {
        MessageDispatcherServlet servlet = new MessageDispatcherServlet();
        servlet.setApplicationContext(context);
        servlet.setTransformWsdlLocations(true); // l'adresse du WSDL s'adapte à l'hôte appelant (localhost, gateway, docker)
        return new ServletRegistrationBean<>(servlet, "/ws/*");
    }

    /** WSDL généré depuis le XSD (Contract-First) : http://localhost:8081/ws/insurance.wsdl */
    @Bean(name = "insurance")
    public DefaultWsdl11Definition defaultWsdl11Definition(XsdSchema insuranceSchema) {
        DefaultWsdl11Definition wsdl11Definition = new DefaultWsdl11Definition();
        wsdl11Definition.setPortTypeName("InsurancePort");
        wsdl11Definition.setLocationUri("/ws");
        wsdl11Definition.setTargetNamespace("http://healthcare.com/soap/insurance");
        wsdl11Definition.setSchema(insuranceSchema);
        return wsdl11Definition;
    }

    @Bean
    public XsdSchema insuranceSchema() {
        return new SimpleXsdSchema(new ClassPathResource("xsd/insurance.xsd"));
    }

    /** Chaque message entrant ET sortant est validé contre le XSD : le contrat est garanti à l'exécution. */
    @Override
    public void addInterceptors(List<EndpointInterceptor> interceptors) {
        PayloadValidatingInterceptor validator = new PayloadValidatingInterceptor();
        validator.setXsdSchema(insuranceSchema());
        validator.setValidateRequest(true);
        validator.setValidateResponse(true);
        interceptors.add(validator);
    }

    @Bean
    public BusinessFaultResolver businessFaultResolver() {
        BusinessFaultResolver resolver = new BusinessFaultResolver();
        resolver.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return resolver;
    }

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
