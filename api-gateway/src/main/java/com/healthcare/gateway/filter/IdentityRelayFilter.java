package com.healthcare.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Filtre global appliqué à toutes les routes :
 *  1. supprime les en-têtes X-User-* envoyés par le client (anti-usurpation) ;
 *  2. ajoute l'identité extraite du JWT validé (X-User-Id = patientId ou login, X-User-Role) ;
 *  3. journalise le routage (preuve "Gateway : routage des requêtes").
 */
@Component
public class IdentityRelayFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(IdentityRelayFilter.class);
    public static final String USER_ID = "X-User-Id";
    public static final String USER_ROLE = "X-User-Role";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        String routeId = route == null ? "?" : route.getId();

        return exchange.getPrincipal()
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(auth -> {
                    String patientId = auth.getToken().getClaimAsString("patientId");
                    List<String> roles = auth.getToken().getClaimAsStringList("roles");
                    String userId = patientId != null ? patientId : auth.getName();
                    String role = roles == null || roles.isEmpty() ? "" : roles.get(0);
                    return new String[]{userId, role};
                })
                .defaultIfEmpty(new String[]{null, null})
                .flatMap(identite -> {
                    ServerWebExchange relaye = exchange.mutate().request(r -> r.headers(h -> {
                        h.remove(USER_ID);
                        h.remove(USER_ROLE);
                        if (identite[0] != null) {
                            h.set(USER_ID, identite[0]);
                            h.set(USER_ROLE, identite[1]);
                        }
                    })).build();
                    log.info("[Gateway] {} {} -> route '{}' (utilisateur={}, rôle={})",
                            exchange.getRequest().getMethod(), exchange.getRequest().getURI().getPath(), routeId,
                            identite[0], identite[1]);
                    return chain.filter(relaye);
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
