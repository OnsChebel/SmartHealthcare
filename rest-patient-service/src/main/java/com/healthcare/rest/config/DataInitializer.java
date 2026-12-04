package com.healthcare.rest.config;

import com.healthcare.rest.entity.Creneau;
import com.healthcare.rest.entity.Ordonnance;
import com.healthcare.rest.entity.Patient;
import com.healthcare.rest.repository.CreneauRepository;
import com.healthcare.rest.repository.OrdonnanceRepository;
import com.healthcare.rest.repository.PatientRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Données FICTIVES chargées au démarrage.
 * Les identifiants patients (P001..P004) et les vignettes CNAM sont identiques à ceux du service SOAP.
 * Les créneaux sont générés à partir de la date du jour : la démo affiche toujours des créneaux futurs.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private final PatientRepository patients;
    private final CreneauRepository creneaux;
    private final OrdonnanceRepository ordonnances;

    public DataInitializer(PatientRepository patients, CreneauRepository creneaux, OrdonnanceRepository ordonnances) {
        this.patients = patients;
        this.creneaux = creneaux;
        this.ordonnances = ordonnances;
    }

    @Override
    public void run(String... args) {
        patients.saveAll(List.of(
                new Patient("P001", "Mansouri", "Sami", "+216 22 123 456", "sami.mansouri@example.tn",
                        "14 Rue de la Liberté, Tunis", "CNAM-1001-2026"),
                new Patient("P002", "Ben Salah", "Leila", "+216 98 555 010", "leila.bensalah@example.tn",
                        "3 Avenue Habib Bourguiba, Sfax", "CNAM-1002-2026"),
                new Patient("P003", "Haddad", "Karim", "+216 55 777 333", "karim.haddad@example.tn",
                        "22 Rue Ibn Khaldoun, Sousse", "CNAM-1003-2024"),
                new Patient("P004", "Gharbi", "Amira", "+216 20 444 888", "amira.gharbi@example.tn",
                        "7 Rue de Carthage, Ariana", "CNAM-1004-2026")));

        String[][] medecins = {
                {"Dr. Ben Ali", "Cardiologie"},
                {"Dr. Trabelsi", "Médecine Générale"},
                {"Dr. Jaziri", "Pneumologie"}};
        LocalTime[] heures = {LocalTime.of(9, 0), LocalTime.of(10, 30), LocalTime.of(14, 0)};
        int n = 1;
        for (int jour = 1; jour <= 5; jour++) {
            LocalDate date = LocalDate.now().plusDays(jour);
            for (String[] m : medecins) {
                for (LocalTime h : heures) {
                    creneaux.save(new Creneau("CR-" + (n++), m[0], m[1], LocalDateTime.of(date, h)));
                }
            }
        }

        ordonnances.saveAll(List.of(
                new Ordonnance("ORD-101", "P001", LocalDate.now().minusDays(50), "Dr. Ben Ali", true,
                        List.of("Bisoprolol 5mg", "Aspirine 100mg")),
                new Ordonnance("ORD-102", "P001", LocalDate.now().minusDays(30), "Dr. Trabelsi", false,
                        List.of("Paracétamol 1g")),
                new Ordonnance("ORD-201", "P002", LocalDate.now().minusDays(20), "Dr. Trabelsi", true,
                        List.of("Metformine 850mg")),
                new Ordonnance("ORD-301", "P003", LocalDate.now().minusDays(15), "Dr. Jaziri", true,
                        List.of("Tiotropium 18µg")),
                new Ordonnance("ORD-401", "P004", LocalDate.now().minusDays(10), "Dr. Jaziri", true,
                        List.of("Salbutamol 100µg"))));
    }
}
