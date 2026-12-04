package com.healthcare.gateway.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

/**
 * Comptes de DÉMONSTRATION (mots de passe stockés hachés en BCrypt).
 * Dans un vrai système : annuaire / base utilisateurs / serveur d'identité (Keycloak...).
 */
@Component
public class DemoUsers {

    public record Utilisateur(String username, String hash, String role, String patientId, String nom) {
    }

    private final Map<String, Utilisateur> comptes;
    private final PasswordEncoder encoder;

    public DemoUsers(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.comptes = Map.of(
                "sami", new Utilisateur("sami", encoder.encode("patient123"), "PATIENT", "P001", "Sami Mansouri"),
                "leila", new Utilisateur("leila", encoder.encode("patient123"), "PATIENT", "P002", "Leila Ben Salah"),
                "dr.benali", new Utilisateur("dr.benali", encoder.encode("medecin123"), "MEDECIN", null, "Dr. Ben Ali"),
                "admin", new Utilisateur("admin", encoder.encode("admin123"), "ADMIN", null, "Administrateur"));
    }

    public Optional<Utilisateur> authentifier(String username, String motDePasse) {
        if (username == null || motDePasse == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(comptes.get(username)).filter(u -> encoder.matches(motDePasse, u.hash()));
    }
}
