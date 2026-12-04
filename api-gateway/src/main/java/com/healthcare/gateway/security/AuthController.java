package com.healthcare.gateway.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** POST /auth/login : vérifie l'identifiant / mot de passe et délivre un JWT signé. */
@RestController
@RequestMapping("/auth")
public class AuthController {

    public record LoginRequest(String username, String password) {
    }

    private final DemoUsers users;
    private final JwtEncoder encoder;
    private final long dureeMinutes;

    public AuthController(DemoUsers users, JwtEncoder encoder,
                          @Value("${securite.jwt.duree-minutes:120}") long dureeMinutes) {
        this.users = users;
        this.encoder = encoder;
        this.dureeMinutes = dureeMinutes;
    }

    @PostMapping("/login")
    public Mono<ResponseEntity<Map<String, Object>>> login(@RequestBody LoginRequest req) {
        return Mono.fromSupplier(() -> users.authentifier(req.username(), req.password())
                .map(u -> ResponseEntity.ok(reponse(u)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("erreur", "Identifiant ou mot de passe incorrect"))));
    }

    private Map<String, Object> reponse(DemoUsers.Utilisateur u) {
        Instant maintenant = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("smart-healthcare-gateway")
                .subject(u.username())
                .issuedAt(maintenant)
                .expiresAt(maintenant.plus(dureeMinutes, ChronoUnit.MINUTES))
                .claim("roles", List.of(u.role()))
                .claim("nom", u.nom());
        if (u.patientId() != null) {
            claims.claim("patientId", u.patientId());
        }
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                claims.build())).getTokenValue();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", token);
        body.put("type", "Bearer");
        body.put("expireDansSecondes", dureeMinutes * 60);
        body.put("username", u.username());
        body.put("role", u.role());
        body.put("nom", u.nom());
        body.put("patientId", u.patientId());
        return body;
    }
}
