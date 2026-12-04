package com.healthcare.rest;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * La classe principale est dans le package racine "com.healthcare.rest" :
 * Spring Boot scanne ainsi automatiquement les entités JPA, repositories et contrôleurs des sous-packages.
 */
@SpringBootApplication
public class RestPatientServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(RestPatientServiceApplication.class, args);
    }
}
