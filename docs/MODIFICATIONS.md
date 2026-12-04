# Modifications apportées au code existant (et pourquoi)

Le code de départ contenait 2 services (SOAP, REST) et des brouillons de contrats. Rien n'a été supprimé sans remplacement.

## Fichiers existants modifiés

| Fichier | Modification | Raison |
|---|---|---|
| `pom.xml` (racine) | devient un POM **agrégateur** (`packaging pom` + `modules`) | l'ancien ne construisait aucun module |
| `soap-insurance-service/.../xsd/insurance.xsd` | types simples avec `pattern`/`enumeration`, `xs:date`, `xs:decimal`, opération `consulterDossierPatient`, éléments `*Fault`, `codeActe` → `lettreCleActe` | validation stricte, montants exacts, SOAP Faults déclarés dans le WSDL, nommage cohérent |
| `soap-insurance-service/.../InsuranceEndpoint.java` | logique déplacée dans `InsuranceService` ; l'endpoint ne fait plus que convertir XML ↔ métier | séparation des couches, tests unitaires possibles |
| (règle) `verifierDroitsCNAM` | non éligible ⇒ **0 %** + `NON_COUVERT` (avant : 50 %) ; vérifie la vignette ET la date de validité | incohérence « non éligible mais remboursé à 50 % » |
| (règle) `emettreFeuilleDeSoins` | vérifie les droits avant de certifier ; refuse un montant ≤ 0 | avant, une vignette invalide était quand même « CERTIFIEE_CNAM » |
| (règle) `comparerGaranties` | taux calculés selon le régime et l'acte | avant : 80/50 codés en dur et recommandation toujours « A » |
| `soap-insurance-service/.../WebServiceConfig.java` | + validation XSD des messages (`PayloadValidatingInterceptor`), + résolveur de SOAP Fault, + `Clock` | contrat garanti à l'exécution |
| `soap-insurance-service/pom.xml` | + actuator, + spring-ws-test | health check Docker, tests d'intégration SOAP |
| `rest-patient-service/pom.xml` | springdoc **2.8.5 → 3.1.1**, + JPA/H2, + validation, + actuator | springdoc 2.x ne supporte pas Spring Boot 4 ; persistance comme au TP REST |
| `rest-patient-service` (code) | contrôleur unique remplacé par contrôleur + service transactionnel + repositories + DTO ; classe principale déplacée dans `com.healthcare.rest` | lien créneau ↔ rendez-vous, double réservation impossible, validation, erreurs `problem+json`, contrôle d'accès patient ; package racine nécessaire au scan JPA |
| `rest-patient-service` (données) | créneaux générés à partir de la date du jour | les créneaux du 20/11/2026 étaient déjà passés |
| (REST) DELETE rendez-vous | passe le statut à `ANNULE` au lieu de supprimer | traçabilité |
| `docs/contracts/*` | régénérés à partir du code (WSDL, OpenAPI corrigé, SDL finale) + `.proto` | l'OpenAPI indiquait le port 8088 et de mauvais codes (200 au lieu de 201/204) |
| `docs/architecture.md` | mis à jour | architecture finale |

Fichiers supprimés : `model/*.java` et `PatientPortalController.java` de l'ancien package (remplacés par `entity/`, `dto/`, `controller/`),
`RestPatientServiceApplication(Tests)` de l'ancien package (déplacés), `SoapInsuranceServiceApplicationTests` (remplacé par de vrais tests).

## Nouveaux modules

`telemetry-grpc-service`, `iot-sensor-simulator`, `graphql-dashboard-service`, `orchestrator-service`, `api-gateway`, `frontend`,
Dockerfiles, `docker-compose.yml`, documentation (`docs/`), collection Postman, client Python SOAP (interopérabilité).

## Versions

Spring Boot **4.1.2** et Java **21** conservés partout. Ajouts : Spring Cloud 2025.1.4 (gateway), springdoc 3.1.1,
grpc-java 1.68.1 / Protobuf 3.25.5, React 19 + Vite 8.

## Corrections après exécution des scénarios (04/12/2026)

Constats faits en exécutant SC-02, SC-03 et SC-06 sur la plateforme réelle :

| # | Constat | Correction | Fichiers |
|---|---|---|---|
| 1 | Une aggravation (2e alerte CRITIQUE du même patient) déclenchait une **2e ambulance** et une 2e feuille de soins. | REST : si une intervention AMBULANCE est déjà ouverte pour le patient depuis moins de 10 min, elle est réutilisée (réponse **200**, `reutilisee: true`) ; l'orchestrateur n'émet pas de 2e feuille (étape `IGNOREE`) ; GraphQL met à jour la fiche existante (une fiche par intervention, score = maximum). | `PortailPatientService`, `InterventionController`, `Dtos`, `EmergencyWorkflow`, `DashboardStore` |
| 2 | Le compteur « patients non couverts pris en charge » comptait les fiches (4 pour un seul patient). | Il compte les patients distincts. | `DashboardStore` |
| 3 | REST 400 : message générique « Invalid request content ». | La réponse `problem+json` contient `erreurs` : champ -> raison. | `GlobalExceptionHandler` |

Tests ajoutés : `uneAggravationNEnvoiePasUneDeuxiemeAmbulance` (REST), `uneAggravationNEnvoiePasUneDeuxiemeAmbulanceNiUneDeuxiemeFeuille` (orchestrateur), `uneAggravationMetAJourLaFicheDeLIntervention...` (GraphQL) ; `donneesInvalidesRenvoient400` vérifie désormais `erreurs`.
