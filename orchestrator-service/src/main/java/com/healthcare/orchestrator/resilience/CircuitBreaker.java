package com.healthcare.orchestrator.resilience;

import java.time.Duration;
import java.time.Instant;

/**
 * Disjoncteur (circuit breaker) minimaliste, écrit à la main pour être expliqué simplement :
 *  FERME       : les appels passent ; on compte les échecs consécutifs.
 *  OUVERT      : après N échecs, on n'appelle plus le service pendant X secondes (échec immédiat).
 *  SEMI_OUVERT : le délai est écoulé, on laisse passer UN appel de test ; succès -> FERME, échec -> OUVERT.
 * Intérêt : ne pas attendre un timeout à chaque alerte quand un service est en panne.
 */
public class CircuitBreaker {

    public enum Etat { FERME, OUVERT, SEMI_OUVERT }

    public record Snapshot(String service, Etat etat, int echecsConsecutifs, Instant ouvertJusqua,
                           String derniereErreur) {
    }

    private final String service;
    private final int seuil;
    private final Duration dureeOuverture;

    private Etat etat = Etat.FERME;
    private int echecs;
    private Instant ouvertJusqua;
    private String derniereErreur;

    public CircuitBreaker(String service, int seuil, Duration dureeOuverture) {
        this.service = service;
        this.seuil = seuil;
        this.dureeOuverture = dureeOuverture;
    }

    public synchronized boolean autoriserAppel() {
        if (etat == Etat.OUVERT) {
            if (Instant.now().isAfter(ouvertJusqua)) {
                etat = Etat.SEMI_OUVERT;
                return true;
            }
            return false;
        }
        return true;
    }

    public synchronized void succes() {
        echecs = 0;
        etat = Etat.FERME;
        ouvertJusqua = null;
    }

    public synchronized void echec(String erreur) {
        echecs++;
        derniereErreur = erreur;
        if (etat == Etat.SEMI_OUVERT || echecs >= seuil) {
            etat = Etat.OUVERT;
            ouvertJusqua = Instant.now().plus(dureeOuverture);
        }
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(service, etat, echecs, ouvertJusqua, derniereErreur);
    }
}
