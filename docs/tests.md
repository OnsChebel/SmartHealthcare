# Stratégie de tests

> Règle : un test n'est **PASS** que s'il a été exécuté et qu'une preuve est conservée (rapport Maven, capture, log, réponse XML/JSON).
> Les colonnes « Résultat obtenu » et « Statut » sont à remplir lors de vos exécutions.

## 1. Pyramide de tests

| Niveau | Objectif | Outils | Où |
|---|---|---|---|
| Unitaire | règles métier, calculs, validations, cas limites | JUnit 5, Mockito | `InsuranceServiceTest`, `AlertEngineTest`, `EmergencyWorkflowTest` |
| Contrat | le service respecte son WSDL / OpenAPI / SDL / .proto | MockWebServiceClient + validation XSD, MockMvc + `/v3/api-docs`, GraphQlTester, serveur gRPC in-process | `InsuranceEndpointIntegrationTest`, `PatientPortalApiTest`, `DashboardGraphQlTest`, `TelemetryGrpcServiceTest` |
| Intégration (service) | contexte Spring complet + base H2 + sérialisation réelle | `@SpringBootTest` | idem |
| Sécurité | 401 / 403 / jeton falsifié / accès propriétaire | WebTestClient, MockMvc | `GatewaySecurityTest`, `PatientPortalApiTest` |
| Bout en bout | les 6 scénarios métier via la gateway, conteneurs Docker | client Web, Postman/Newman, simulateur IoT, SoapUI, grpcurl | section 3 |
| Performance | latence des alertes, débit, temps de réponse gateway | indicateurs du workflow, `curl -w`, k6/JMeter (optionnel) | section 4 |

Exécution : `.\mvnw.cmd clean verify` à la racine → rapports dans `*/target/surefire-reports/` (à conserver comme preuve).

### Tests automatisés fournis

| Classe | Tests | Ce qui est vérifié |
|---|---|---|
| `InsuranceServiceTest` | 9 | taux 80/50/0, droits expirés, vignette erronée, patient inconnu, calcul de la part remboursée, montant négatif, comparaison |
| `InsuranceEndpointIntegrationTest` | 8 | messages SOAP réels, réponse valide XSD, SOAP Fault (XSD et métier), WSDL publié (5 opérations + faults) |
| `PatientPortalApiTest` | 9 | 200/201/204/400/403/404/409, cycle CRUD complet, verrou de créneau, OpenAPI publié |
| `AlertEngineTest` | 5 | pas de fausse alerte, priorisation CRITIQUE/MOYENNE, chute, validation des mesures |
| `TelemetryGrpcServiceTest` | 2 | streaming bidirectionnel + abonnement serveur + unary, statuts `NOT_FOUND` / `INVALID_ARGUMENT` |
| `DashboardGraphQlTest` | 5 | consolidation, sélection des champs (aucun appel inutile), réponse partielle, NOT_FOUND, mutation |
| `EmergencyWorkflowTest` | 5 | scénarios 2, 3, 4 (SOAP en panne, REST en panne), circuit breaker |
| `GatewaySecurityTest` | 6 | login, 401 sans jeton, jeton falsifié, 403 selon rôle, accès médecin |

## 2. Outils par protocole

| Protocole | Test manuel | Test automatisé |
|---|---|---|
| SOAP | SoapUI (importer `http://localhost:8081/ws/insurance.wsdl`), console SOAP du client Web | `MockWebServiceClient` + `validPayload(xsd)` |
| REST | Postman, Swagger UI `http://localhost:8082/swagger-ui.html` | MockMvc |
| GraphQL | GraphiQL `http://localhost:8083/graphiql`, Postman | `ExecutionGraphQlServiceTester` |
| gRPC | simulateur IoT, Postman gRPC, grpcurl | serveur/canal **in-process** |
| Gateway | Postman (`docs/postman/`) | WebTestClient |

## 3. Scénarios métier de bout en bout

Préconditions communes : `docker compose up --build -d`, tous les conteneurs `running`, client Web sur http://localhost:3000.

### SC-01 — Prise de rendez-vous classique
| Champ | Contenu |
|---|---|
| Objectif | Un patient réserve un rendez-vous (REST) et l'information est cohérente. |
| Données | compte `sami` / `patient123` (P001), spécialité Cardiologie |
| Étapes | 1. Se connecter (POST `/auth/login`). 2. Portail patient → filtrer « Cardiologie » (GET `/api/rest/creneaux`). 3. Cliquer un créneau (POST `/api/rest/rendez-vous`). 4. Cliquer « Déplacer » puis un autre créneau (PUT). 5. Se connecter en `dr.benali` → Portail patient, P001 : le RDV est visible. |
| Résultat attendu | 201 + statut `CONFIRME` ; le créneau disparaît des créneaux libres ; PUT → `MODIFIE` ; une 2e réservation du même créneau → 409. |
| Résultat obtenu | |
| Statut | PASS / FAIL |
| Preuves | capture du portail, réponse JSON 201 (onglet Réseau du navigateur ou Postman), test `PatientPortalApiTest` |

### SC-02 — Alerte médicale critique à domicile (workflow complet, 4 protocoles)
| Champ | Contenu |
|---|---|
| Objectif | Une alerte gRPC déclenche automatiquement SOAP → REST → SOAP → GraphQL. |
| Données | patient P001 (couvert, filière publique) |
| Étapes | 1. `dr.benali` → Télémétrie → P001 → « Détresse cardio-respiratoire » (ou `docker compose run --rm iot-sensor --patient P001 --scenario CRITIQUE --nombre 3`). 2. Onglet Workflows. 3. Tableau de bord → P001. |
| Appels | gRPC `StreamVitals` → gRPC `SubscribeAlerts` → SOAP `consulterDossierPatient` → SOAP `verifierDroitsCNAM` → REST `POST /interventions` → SOAP `emettreFeuilleDeSoins` → GraphQL `enregistrerInterventionUrgence` |
| Résultat attendu | alerte `CRITIQUE` (score ≥ 7) ; workflow `TERMINE`, 6 étapes OK ; `AMBULANCE_ENVOYEE` ; fiche visible avec `COUVERT` ; risque du patient = `CRITIQUE`. |
| Résultat obtenu | |
| Statut | |
| Preuves | sortie du simulateur, `docker compose logs orchestrator-service`, capture de la timeline du workflow, capture du tableau de bord |

### SC-03 — Patient non couvert
| Champ | Contenu |
|---|---|
| Objectif | Un problème administratif ne bloque jamais l'urgence. |
| Données | patient **P003** (droits expirés le 31/12/2025) |
| Étapes | Télémétrie → P003 → « Détresse cardio-respiratoire » (ou Workflows → « Déclarer une désaturation critique » sur P003). |
| Résultat attendu | étape `VERIFIER_DROITS_CNAM` OK avec « NON COUVERT → prise en charge MAINTENUE » ; intervention déclenchée ; facturation `IGNOREE` (différée) ; fiche GraphQL `NON_COUVERT` ; KPI « patients non couverts pris en charge » +1. |
| Résultat obtenu | |
| Statut | |
| Preuves | capture du workflow, réponse SOAP `verifierDroitsCNAM` P003 (console SOAP), test `scenario3_patientNonCouvertMaisPrisEnCharge` |

### SC-04 — Microservice indisponible
| Champ | Contenu |
|---|---|
| Objectif | Timeout, retry, circuit breaker et mode dégradé. |
| Étapes | 1. `docker compose stop soap-insurance-service`. 2. Déclarer 4 alertes critiques (P001). 3. Onglet « État des services ». 4. Tableau de bord P001 (couverture). 5. `docker compose start soap-insurance-service`, attendre 20 s, nouvelle alerte. |
| Résultat attendu | workflows `TERMINE_MODE_DEGRADE` ; étapes SOAP `DEGRADE` « après 3 tentatives » puis « circuit OUVERT (appel non tenté) » ; intervention REST quand même déclenchée ; statut administratif `INCONNU` ; disjoncteur SOAP `OUVERT` puis `FERME` après redémarrage ; GraphQL renvoie une réponse partielle (`couverture` = INCONNU). Variante : arrêter `telemetry-grpc-service` → `dernieresConstantes` = null + `errors[].extensions.code = SERVICE_INDISPONIBLE` ; l'orchestrateur se réabonne seul au redémarrage. |
| Résultat obtenu | |
| Statut | |
| Preuves | logs `[Résilience] SOAP - tentative 1/3 échouée`, capture de l'état des services, tests `scenario4_*` et `circuitBreakerSOuvreApres3Echecs...` |

### SC-05 — Données biométriques normales
| Champ | Contenu |
|---|---|
| Étapes | Télémétrie → P004 → « Constantes normales » (5 mesures). |
| Résultat attendu | 5 mesures valides, **0 alerte** ; « mesures reçues » +5 ; tableau de bord P004 : constantes affichées, pas de nouvelle fiche. |
| Résultat obtenu | |
| Statut | |
| Preuves | résultat de simulation, KPI, test `mesureNormaleNeDeclencheAucuneAlerte` |

### SC-06 — Données invalides
| Champ | Contenu |
|---|---|
| Étapes | Télémétrie → « Données invalides » (ou `--scenario INVALIDE`). SOAP : modèle « XML non conforme au XSD ». REST : POST rendez-vous avec `patientId: "patient-1"`. |
| Résultat attendu | gRPC : `valide=false` + liste d'erreurs, le flux reste ouvert, aucune alerte ; « mesures rejetées » augmente. SOAP : Fault `Client` (validation XSD). REST : 400 `problem+json`. Les services restent opérationnels. |
| Résultat obtenu | |
| Statut | |
| Preuves | réponse SOAP Fault, réponse 400, résultat de simulation, tests associés |

## 4. Performance (objectifs à mesurer)

| Indicateur | Objectif théorique (démo locale) | Comment mesurer | Mesuré |
|---|---|---|---|
| Latence alerte → fin du workflow | < 1 s (services sains) | champ `latenceAlerteMs` de chaque workflow (onglet Workflows) | |
| Latence en mode dégradé (circuit ouvert) | < 1 s grâce au circuit breaker | idem, SOAP arrêté, 4e alerte | |
| Temps de réponse gateway (GET créneaux) | < 100 ms | `curl -o NUL -s -w "%{time_total}" -H "Authorization: Bearer <jwt>" http://localhost:8888/api/rest/creneaux` | |
| Débit du flux gRPC | ≥ 100 mesures/s sur un flux | simulateur `--nombre 1000 --intervalle 0` | |
| Requêtes simultanées | 50 utilisateurs sans erreur 5xx | k6 / JMeter (optionnel) | |

Ce sont des **objectifs**, pas des résultats : ne présenter que les valeurs réellement mesurées sur votre machine.

## 5. Sécurité

| Test | Attendu | Couvert par |
|---|---|---|
| Accès sans jeton | 401 | `GatewaySecurityTest.sansJetonAccesRefuse401` |
| Jeton falsifié / expiré | 401 | `jetonFalsifieRefuse` |
| Patient → tableau de bord / SOAP / orchestrateur | 403 | `unPatientNAccedePasAuTableauDeBordNiAuSoap` |
| Patient P001 → dossier de P002 (IDOR) | 403 | `unPatientNePeutPasLireLeDossierDUnAutre` |
| Usurpation d'en-tête `X-User-Role: ADMIN` envoyé par le client | ignoré (supprimé par la gateway) | `IdentityRelayFilter` (à vérifier avec Postman) |
| Validation des entrées | 400 / SOAP Fault / `valide=false` | SC-06 |
| Mots de passe | stockés hachés (BCrypt) | `DemoUsers` |
