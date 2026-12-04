package com.healthcare.graphql.config;

import com.healthcare.graphql.client.PatientIntrouvableException;
import com.healthcare.graphql.client.ServiceIndisponibleException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Gestion des erreurs GraphQL : chaque exception devient une entrée de "errors" avec un code clair,
 * le chemin du champ concerné (path) et des extensions. Les autres champs restent renvoyés (réponse partielle).
 */
@Component
public class GraphQlErrorConfig extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof PatientIntrouvableException) {
            return erreur(env, ErrorType.NOT_FOUND, ex.getMessage(), Map.of("code", "PATIENT_INTROUVABLE"));
        }
        if (ex instanceof ServiceIndisponibleException s) {
            return erreur(env, ErrorType.INTERNAL_ERROR, ex.getMessage(),
                    Map.of("code", "SERVICE_INDISPONIBLE", "service", s.getService()));
        }
        if (ex instanceof IllegalArgumentException) {
            return erreur(env, ErrorType.BAD_REQUEST, ex.getMessage(), Map.of("code", "REQUETE_INVALIDE"));
        }
        return null; // erreur inattendue : traitement par défaut (INTERNAL_ERROR sans détail technique)
    }

    private static GraphQLError erreur(DataFetchingEnvironment env, ErrorType type, String message,
                                       Map<String, Object> extensions) {
        return GraphqlErrorBuilder.newError(env).errorType(type).message(message).extensions(extensions).build();
    }
}
