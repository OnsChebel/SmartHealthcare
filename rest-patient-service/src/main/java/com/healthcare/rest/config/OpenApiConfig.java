package com.healthcare.rest.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI portailPatientOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Healthcare - Portail Patient (REST)")
                        .version("1.0.0")
                        .description("Créneaux, rendez-vous (CRUD), profil patient, ordonnances et interventions "
                                + "d'urgence. Données fictives. Erreurs au format application/problem+json.")
                        .contact(new Contact().name("Projet SOC 3ING GINF")))
                .servers(List.of(
                        new Server().url("http://localhost:8888").description("Via l'API Gateway (JWT requis)"),
                        new Server().url("http://localhost:8082").description("Accès direct au service")));
    }
}
