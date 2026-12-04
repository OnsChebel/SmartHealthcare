package com.healthcare.orchestrator.resilience;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Stratégie de résilience appliquée à chaque appel sortant :
 *   timeout (configuré dans chaque client) + retry contrôlé (backoff) + circuit breaker par service.
 * Les erreurs MÉTIER ne sont ni réessayées ni comptées comme des pannes.
 */
@Component
public class Resilience {

    private static final Logger log = LoggerFactory.getLogger(Resilience.class);

    private final int tentatives;
    private final long attenteMs;
    private final int seuil;
    private final Duration dureeOuverture;
    private final Map<String, CircuitBreaker> disjoncteurs = new ConcurrentHashMap<>();

    public Resilience(@Value("${resilience.retry.tentatives:3}") int tentatives,
                      @Value("${resilience.retry.attente-ms:300}") long attenteMs,
                      @Value("${resilience.circuit.seuil-echecs:3}") int seuil,
                      @Value("${resilience.circuit.duree-ouverture-secondes:20}") long dureeOuvertureSecondes) {
        this.tentatives = Math.max(1, tentatives);
        this.attenteMs = attenteMs;
        this.seuil = seuil;
        this.dureeOuverture = Duration.ofSeconds(dureeOuvertureSecondes);
        for (String s : List.of("SOAP", "REST", "GraphQL")) {
            disjoncteur(s);
        }
    }

    public CircuitBreaker disjoncteur(String service) {
        return disjoncteurs.computeIfAbsent(service, s -> new CircuitBreaker(s, seuil, dureeOuverture));
    }

    public <T> T appeler(String service, Supplier<T> action) {
        CircuitBreaker cb = disjoncteur(service);
        if (!cb.autoriserAppel()) {
            throw new ServiceIndisponibleException(service, "circuit OUVERT (appel non tenté)", null);
        }
        RuntimeException derniere = null;
        for (int essai = 1; essai <= tentatives; essai++) {
            try {
                T resultat = action.get();
                cb.succes();
                return resultat;
            } catch (ErreurMetierException e) {
                cb.succes(); // le service a répondu : ce n'est pas une panne
                throw e;
            } catch (RuntimeException e) {
                derniere = e;
                log.warn("[Résilience] {} - tentative {}/{} échouée : {}", service, essai, tentatives, e.getMessage());
                if (essai < tentatives) {
                    pause(attenteMs * essai); // backoff linéaire
                }
            }
        }
        cb.echec(derniere.getMessage());
        throw new ServiceIndisponibleException(service, "échec après " + tentatives + " tentative(s) - "
                + derniere.getMessage(), derniere);
    }

    public List<CircuitBreaker.Snapshot> etats() {
        return disjoncteurs.values().stream().map(CircuitBreaker::snapshot).toList();
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
