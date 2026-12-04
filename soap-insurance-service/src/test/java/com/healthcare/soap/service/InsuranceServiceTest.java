package com.healthcare.soap.service;

import com.healthcare.soap.domain.FeuilleSoin;
import com.healthcare.soap.domain.ResultatDroits;
import com.healthcare.soap.exception.SoapBusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

/** Tests unitaires des règles métier CNAM (aucun Spring, aucun SOAP : exécution en millisecondes). */
class InsuranceServiceTest {

    private InsuranceService service;

    @BeforeEach
    void setUp() {
        // Horloge figée : les tests ne dépendent pas de la date du jour.
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Africa/Tunis"));
        service = new InsuranceService(clock);
    }

    @Test
    void patientFilierePubliqueEstCouvertA80() {
        ResultatDroits r = service.verifierDroits("P001", "CNAM-1001-2026", "C");
        assertTrue(r.eligible());
        assertEquals("COUVERT", r.statutCouverture());
        assertEquals(80, r.tauxRemboursement());
    }

    @Test
    void patientFilierePriveeEstCouvertA50SaufChirurgie() {
        assertEquals(50, service.verifierDroits("P002", "CNAM-1002-2026", "CS").tauxRemboursement());
        assertEquals(80, service.verifierDroits("P002", "CNAM-1002-2026", "KC").tauxRemboursement());
    }

    @Test
    void droitsExpiresDonnentNonCouvertEtTauxZero() {
        ResultatDroits r = service.verifierDroits("P003", "CNAM-1003-2024", "C");
        assertFalse(r.eligible());
        assertEquals("NON_COUVERT", r.statutCouverture());
        assertEquals(0, r.tauxRemboursement());
    }

    @Test
    void vignetteQuiNeCorrespondPasDonneNonCouvert() {
        ResultatDroits r = service.verifierDroits("P001", "CNAM-9999-2026", "C");
        assertFalse(r.eligible());
        assertEquals(0, r.tauxRemboursement());
    }

    @Test
    void patientInconnuLeveUneErreurMetier() {
        SoapBusinessException ex = assertThrows(SoapBusinessException.class,
                () -> service.consulterDossier("consulterDossierPatient", "P999"));
        assertEquals("PATIENT_INCONNU", ex.getCode());
        assertEquals("consulterDossierPatient", ex.getOperation());
    }

    @Test
    void feuilleDeSoinsCertifieeAvecCalculDeLaPartRemboursee() {
        FeuilleSoin f = service.emettreFeuille("P001", "CNAM-1001-2026", "CS", new BigDecimal("50.000"));
        assertEquals("CERTIFIEE_CNAM", f.statutValidation());
        assertEquals(new BigDecimal("40.000"), f.partRemboursee());
        assertTrue(service.historique("P001").contains(f));
    }

    @Test
    void feuilleDeSoinsNonPriseEnChargeSiDroitsExpires() {
        FeuilleSoin f = service.emettreFeuille("P003", "CNAM-1003-2024", "C", new BigDecimal("30"));
        assertEquals("NON_PRISE_EN_CHARGE", f.statutValidation());
        assertEquals(0, f.partRemboursee().compareTo(BigDecimal.ZERO));
    }

    @Test
    void montantNegatifRefuse() {
        assertThrows(SoapBusinessException.class,
                () -> service.emettreFeuille("P001", "CNAM-1001-2026", "C", new BigDecimal("-5")));
    }

    @Test
    void comparaisonDesGaranties() {
        assertTrue(service.recommandation("FILIERE_PRIVEE", "FILIERE_PUBLIQUE", "CS").contains("FILIERE_PUBLIQUE"));
        assertTrue(service.recommandation("FILIERE_PUBLIQUE", "FILIERE_PUBLIQUE", "C").startsWith("Couverture équivalente"));
    }
}
