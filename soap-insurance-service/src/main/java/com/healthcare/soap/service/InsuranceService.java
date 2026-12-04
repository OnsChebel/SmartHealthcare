package com.healthcare.soap.service;

import com.healthcare.soap.domain.FeuilleSoin;
import com.healthcare.soap.domain.PatientAssure;
import com.healthcare.soap.domain.ResultatDroits;
import com.healthcare.soap.exception.SoapBusinessException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Logique métier du système "legacy" CNAM / dossier patient.
 * Volontairement indépendante de SOAP : elle est testable avec de simples tests JUnit.
 *
 * Règles (simulées, non officielles) :
 *  - patient inconnu                                  -> SOAP Fault PATIENT_INCONNU
 *  - vignette différente de celle du dossier          -> NON_COUVERT, taux 0 %
 *  - date de fin de validité dépassée                 -> NON_COUVERT, taux 0 %
 *  - sinon COUVERT, taux selon le régime et l'acte    -> 80 % ou 50 %
 */
@Service
public class InsuranceService {

    public static final String COUVERT = "COUVERT";
    public static final String NON_COUVERT = "NON_COUVERT";
    public static final String CERTIFIEE = "CERTIFIEE_CNAM";
    public static final String NON_PRISE_EN_CHARGE = "NON_PRISE_EN_CHARGE";

    private final Clock clock;
    private final Map<String, PatientAssure> patients = new ConcurrentHashMap<>();
    private final Map<String, List<FeuilleSoin>> historique = new ConcurrentHashMap<>();

    public InsuranceService(Clock clock) {
        this.clock = clock;
        initialiserDonneesFictives();
    }

    // ------------------------------------------------------------------ règles

    /** Taux de remboursement selon le régime et la lettre-clé de l'acte. */
    public static int tauxPour(String regime, String lettreCleActe) {
        return switch (regime) {
            case "FILIERE_PUBLIQUE" -> 80;
            case "FILIERE_PRIVEE" -> "KC".equals(lettreCleActe) ? 80 : 50;
            case "SYSTEME_REMBOURSEMENT" -> 50;
            default -> 0;
        };
    }

    public PatientAssure consulterDossier(String operation, String patientId) {
        return Optional.ofNullable(patients.get(patientId))
                .orElseThrow(() -> new SoapBusinessException(operation, "PATIENT_INCONNU",
                        "Aucun dossier patient pour l'identifiant " + patientId));
    }

    public String statutCouverture(PatientAssure patient) {
        return patient.dateFinValidite().isBefore(LocalDate.now(clock)) ? NON_COUVERT : COUVERT;
    }

    public ResultatDroits verifierDroits(String patientId, String codeVignette, String lettreCleActe) {
        PatientAssure patient = consulterDossier("verifierDroitsCNAM", patientId);

        if (!patient.codeVignetteCNAM().equals(codeVignette)) {
            return new ResultatDroits(false, NON_COUVERT, 0, patient.regime(),
                    "Vignette CNAM non reconnue pour ce patient");
        }
        if (NON_COUVERT.equals(statutCouverture(patient))) {
            return new ResultatDroits(false, NON_COUVERT, 0, patient.regime(),
                    "Droits expirés depuis le " + patient.dateFinValidite());
        }
        int taux = tauxPour(patient.regime(), lettreCleActe);
        return new ResultatDroits(true, COUVERT, taux, patient.regime(),
                "Droits ouverts : prise en charge à " + taux + " %");
    }

    public FeuilleSoin emettreFeuille(String patientId, String codeVignette, String lettreCleActe, BigDecimal montant) {
        if (montant == null || montant.signum() <= 0) {
            throw new SoapBusinessException("emettreFeuilleDeSoins", "MONTANT_INVALIDE",
                    "Le montant de l'acte doit être strictement positif");
        }
        consulterDossier("emettreFeuilleDeSoins", patientId); // fault rattaché à la bonne opération
        // Règle : on vérifie TOUJOURS les droits avant de certifier une feuille de soins.
        ResultatDroits droits = verifierDroits(patientId, codeVignette, lettreCleActe);
        int taux = droits.eligible() ? droits.tauxRemboursement() : 0;
        BigDecimal part = montant.multiply(BigDecimal.valueOf(taux))
                .divide(BigDecimal.valueOf(100), 3, RoundingMode.HALF_UP);

        FeuilleSoin feuille = new FeuilleSoin(
                "FS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                patientId, lettreCleActe, montant.setScale(3, RoundingMode.HALF_UP), part, taux,
                droits.eligible() ? CERTIFIEE : NON_PRISE_EN_CHARGE,
                LocalDate.now(clock));
        historique.computeIfAbsent(patientId, k -> new CopyOnWriteArrayList<>()).add(feuille);
        return feuille;
    }

    public List<FeuilleSoin> historique(String patientId) {
        consulterDossier("consulterHistorique", patientId);
        return List.copyOf(historique.getOrDefault(patientId, List.of()));
    }

    public String recommandation(String regimeA, String regimeB, String lettreCleActe) {
        int a = tauxPour(regimeA, lettreCleActe);
        int b = tauxPour(regimeB, lettreCleActe);
        if (a == b) {
            return "Couverture équivalente (" + a + " %) pour l'acte " + lettreCleActe;
        }
        String meilleur = a > b ? regimeA : regimeB;
        return "Le régime " + meilleur + " offre la meilleure couverture (" + Math.max(a, b)
                + " %) pour l'acte " + lettreCleActe;
    }

    // ------------------------------------------------------------------ données fictives

    private void initialiserDonneesFictives() {
        ajouter(new PatientAssure("P001", "Mansouri", "Sami", LocalDate.of(1958, 3, 14), "A+",
                List.of("Pénicilline"), List.of("Hypertension artérielle", "Insuffisance cardiaque"),
                "CNAM-1001-2026", "FILIERE_PUBLIQUE", LocalDate.of(2027, 12, 31)));
        ajouter(new PatientAssure("P002", "Ben Salah", "Leila", LocalDate.of(1972, 7, 2), "O+",
                List.of(), List.of("Diabète de type 2"),
                "CNAM-1002-2026", "FILIERE_PRIVEE", LocalDate.of(2027, 6, 30)));
        // P003 : droits expirés -> utilisé pour le scénario "patient non couvert"
        ajouter(new PatientAssure("P003", "Haddad", "Karim", LocalDate.of(1949, 11, 21), "B-",
                List.of(), List.of("BPCO"),
                "CNAM-1003-2024", "SYSTEME_REMBOURSEMENT", LocalDate.of(2025, 12, 31)));
        ajouter(new PatientAssure("P004", "Gharbi", "Amira", LocalDate.of(1990, 5, 9), "AB+",
                List.of("Arachides"), List.of("Asthme"),
                "CNAM-1004-2026", "FILIERE_PUBLIQUE", LocalDate.of(2027, 3, 31)));

        List<FeuilleSoin> p001 = new ArrayList<>();
        p001.add(new FeuilleSoin("FS-HIST0001", "P001", "CS", new BigDecimal("45.000"),
                new BigDecimal("36.000"), 80, CERTIFIEE, LocalDate.of(2026, 10, 12)));
        p001.add(new FeuilleSoin("FS-HIST0002", "P001", "Z", new BigDecimal("120.000"),
                new BigDecimal("96.000"), 80, CERTIFIEE, LocalDate.of(2026, 11, 2)));
        historique.put("P001", new CopyOnWriteArrayList<>(p001));
    }

    private void ajouter(PatientAssure p) {
        patients.put(p.patientId(), p);
    }
}
