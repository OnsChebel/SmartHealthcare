# Contrats de services

> Un **contrat de service** décrit, indépendamment de l'implémentation, ce qu'un fournisseur offre :
> opérations, structures de données, erreurs, protocole et adresse. Les consommateurs ne dépendent **que** du contrat.

| Protocole | Fichier (source de vérité) | Version vivante | Copie dans `docs/contracts/` |
|---|---|---|---|
| SOAP | `soap-insurance-service/src/main/resources/xsd/insurance.xsd` | http://localhost:8081/ws/insurance.wsdl | `insurance.xsd`, `insurance.wsdl`, `soap-samples/` |
| REST | code annoté (springdoc) | http://localhost:8082/v3/api-docs · `/swagger-ui.html` | `openapi.yaml` |
| GraphQL | `graphql-dashboard-service/src/main/resources/graphql/schema.graphqls` | http://localhost:8083/graphql/schema · `/graphiql` | `schema.graphqls` |
| gRPC | `telemetry-grpc-service/src/main/proto/telemetry.proto` | (réflexion non activée : on fournit le .proto) | `telemetry.proto` |

## Approche Contract-First

* **SOAP** : on écrit d'abord le XSD → `jaxb2-maven-plugin` génère les classes → Spring-WS génère le WSDL.
  Les consommateurs (orchestrateur, GraphQL) génèrent **leurs propres** classes depuis le **même** XSD (équivalent de `wsimport` en TP).
* **gRPC** : on écrit d'abord le `.proto` → `protobuf-maven-plugin` génère messages + stubs pour le serveur, le simulateur, l'orchestrateur et le tableau de bord.
* **GraphQL** : schéma écrit à la main (schema-first) ; au démarrage, Spring for GraphQL inspecte le schéma et signale dans les logs les champs sans résolveur.
* **REST** : approche code-first (comme le TP) ; le contrat OpenAPI est généré par springdoc puis figé dans `openapi.yaml`
  et vérifié par un test (`PatientPortalApiTest.contratOpenApiPublie`).

## Conventions communes (cohérence entre contrats)

| Élément | Convention | Où c'est vérifié |
|---|---|---|
| Identifiant patient | `P` + 3 chiffres (`P001`) | XSD `pattern`, `@Pattern` REST, `VitalsValidator` gRPC, gateway (`patientId` du JWT) |
| Vignette CNAM | `CNAM-NNNN-AAAA` | XSD `pattern` |
| Lettres-clés | `C, CS, V, K, KC, Z, B, AMI` | XSD `enumeration` |
| Dates | ISO-8601 : `xs:date` (SOAP), date-heure locale `2026-12-05T09:00:00` (REST), `Timestamp` (gRPC), `String` ISO-8601 UTC (GraphQL) | types des contrats |
| Montants | `xs:decimal` 3 décimales (TND) — jamais `double` en SOAP | XSD `fractionDigits` |
| Priorités | `BASSE < MOYENNE < HAUTE < CRITIQUE` (identiques en gRPC et GraphQL) | enums |
| Statut administratif | `COUVERT`, `NON_COUVERT` (SOAP) + `INCONNU` (GraphQL : SOAP indisponible) | enums |
| Erreurs | SOAP Fault + détail XSD · RFC 9457 `problem+json` · `errors[].extensions.code` · `Status` gRPC | voir ci-dessous |
| Authentification | JWT `Authorization: Bearer` à la gateway ; identité relayée par `X-User-Id` / `X-User-Role` | `SecurityConfig`, `AccessGuard` |
| Nommage | français, camelCase (Java/JSON/XML/GraphQL), snake_case dans le .proto (convention Protobuf) | — |

## Dépendances entre contrats

| Consommateur | Contrat consommé | Opérations utilisées |
|---|---|---|
| Orchestrateur | WSDL/XSD SOAP | `consulterDossierPatient`, `verifierDroitsCNAM`, `emettreFeuilleDeSoins` |
| Orchestrateur | OpenAPI REST | `POST /api/rest/interventions` |
| Orchestrateur | SDL GraphQL | mutation `enregistrerInterventionUrgence` |
| Orchestrateur | .proto | `SubscribeAlerts` (streaming serveur) |
| GraphQL | OpenAPI REST | `GET /patients/{id}`, `GET /patients/{id}/ordonnances` |
| GraphQL | WSDL/XSD SOAP | `consulterDossierPatient`, `consulterHistorique` |
| GraphQL | .proto | `GetLatestVitals`, `GetRecentAlerts` (unary) |
| Simulateur IoT | .proto | `StreamVitals` (bidirectionnel) |
| Client Web | gateway | REST, GraphQL, SOAP (console admin), façade HTTP télémétrie |

Comme les consommateurs **génèrent** leur code depuis le contrat du fournisseur, une modification incompatible
(champ renommé, type changé) **casse la compilation** du consommateur : la rupture est détectée au build, pas en production.

---

## 1. SOAP — `InsurancePort` (document/literal, SOAP 1.1)

| Opération | Entrée | Sortie | Fault |
|---|---|---|---|
| `verifierDroitsCNAM` | patientId, codeVignetteCNAM, lettreCleActe | estEligible, statutCouverture, tauxRemboursement (80/50/0), regime, message | `verifierDroitsCNAMFault` |
| `emettreFeuilleDeSoins` | patientId, codeVignetteCNAM, lettreCleActe, montantTotal | numeroFeuilleCertifiee, partRemboursee, tauxApplique, statutValidation | `emettreFeuilleDeSoinsFault` |
| `consulterHistorique` | patientId | feuillesDeSoins[] | `consulterHistoriqueFault` |
| `comparerGaranties` | regimeA, regimeB, lettreCleActe | tauxRegimeA, tauxRegimeB, recommandation | — |
| `consulterDossierPatient` | patientId | dossier (identité, groupe, allergies, antécédents, vignette, régime, validité, statut) | `consulterDossierPatientFault` |

Règles : vignette différente ou droits expirés ⇒ `NON_COUVERT`, taux 0 % (pas une erreur). Patient inconnu ⇒ SOAP Fault `PATIENT_INCONNU`.
Requête non conforme au XSD ⇒ SOAP Fault `Client` (validation automatique entrée **et** sortie).

**Requête**
```xml
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:ins="http://healthcare.com/soap/insurance">
   <soapenv:Header/>
   <soapenv:Body>
      <ins:verifierDroitsCNAMRequest>
         <ins:patientId>P001</ins:patientId>
         <ins:codeVignetteCNAM>CNAM-1001-2026</ins:codeVignetteCNAM>
         <ins:lettreCleActe>C</ins:lettreCleActe>
      </ins:verifierDroitsCNAMRequest>
   </soapenv:Body>
</soapenv:Envelope>
```
**Réponse**
```xml
<SOAP-ENV:Envelope xmlns:SOAP-ENV="http://schemas.xmlsoap.org/soap/envelope/">
   <SOAP-ENV:Body>
      <ns2:verifierDroitsCNAMResponse xmlns:ns2="http://healthcare.com/soap/insurance">
         <ns2:estEligible>true</ns2:estEligible>
         <ns2:statutCouverture>COUVERT</ns2:statutCouverture>
         <ns2:tauxRemboursement>80</ns2:tauxRemboursement>
         <ns2:regime>FILIERE_PUBLIQUE</ns2:regime>
         <ns2:message>Droits ouverts : prise en charge à 80 %</ns2:message>
      </ns2:verifierDroitsCNAMResponse>
   </SOAP-ENV:Body>
</SOAP-ENV:Envelope>
```
**SOAP Fault (patient inconnu)**
```xml
<SOAP-ENV:Fault>
   <faultcode>SOAP-ENV:Client</faultcode>
   <faultstring xml:lang="en">Aucun dossier patient pour l'identifiant P999</faultstring>
   <detail>
      <ns2:consulterDossierPatientFault xmlns:ns2="http://healthcare.com/soap/insurance">
         <ns2:code>PATIENT_INCONNU</ns2:code>
         <ns2:message>Aucun dossier patient pour l'identifiant P999</ns2:message>
         <ns2:horodatage>2026-12-04T15:20:11.532+01:00</ns2:horodatage>
      </ns2:consulterDossierPatientFault>
   </detail>
</SOAP-ENV:Fault>
```
Tous les corps de requête d'exemple sont dans `docs/contracts/soap-samples/` (utilisables dans SoapUI).

## 2. REST — Portail patient

| Méthode | Endpoint | Succès | Erreurs |
|---|---|---|---|
| GET | `/api/rest/creneaux?specialite=` | 200 | 401 |
| GET | `/api/rest/rendez-vous?patientId=` | 200 | 400, 403, 404 |
| GET | `/api/rest/rendez-vous/{id}` | 200 | 403, 404 |
| POST | `/api/rest/rendez-vous` | **201** + `Location` | 400, 403, 404, **409** (créneau pris) |
| PUT | `/api/rest/rendez-vous/{id}` | 200 (`MODIFIE`) | 400, 403, 404, 409 |
| DELETE | `/api/rest/rendez-vous/{id}` | **204** (statut `ANNULE`, idempotent) | 403, 404 |
| GET | `/api/rest/patients` | 200 | 403 (patient) |
| GET / PUT | `/api/rest/patients/{patientId}` | 200 | 400, 403, 404 |
| GET | `/api/rest/patients/{patientId}/ordonnances` | 200 | 403, 404 |
| GET / POST | `/api/rest/interventions` | 200 / **201** | 400, 404 |

Erreur type (RFC 9457) :
```json
{ "type": "about:blank", "title": "Conflit", "status": 409,
  "detail": "Le créneau CR-3 n'est plus disponible", "instance": "/api/rest/rendez-vous" }
```
Double réservation simultanée : empêchée par une **transaction** + **verrou optimiste** (`@Version` sur `Creneau`).

## 3. GraphQL — Tableau de bord

Point d'entrée unique `POST /graphql`. Query : `patientDashboard`, `filtrerPatients`, `historiqueSoinsPatient`,
`interventionsUrgence`, `indicateurs`. Mutation : `enregistrerInterventionUrgence`, `mettreAJourNiveauRisque`.
Pas de Subscription : le rafraîchissement temps réel est assuré par gRPC côté serveur et un polling de 5 s côté client
(une Subscription GraphQL ajouterait WebSocket sans bénéfice pour la démo).

```graphql
query { patientDashboard(patientId: "P003") {
    nomComplet niveauRisque
    dernieresConstantes { frequenceCardiaque saturationOxygene }
    couverture { statut regime }
    interventions { typeAlerte statutAdministratif statutPriseEnCharge }
} }
```
Réponse partielle quand la télémétrie est arrêtée :
```json
{ "data": { "patientDashboard": { "nomComplet": "Karim Haddad", "niveauRisque": "CRITIQUE",
      "dernieresConstantes": null, "couverture": { "statut": "NON_COUVERT", "regime": "SYSTEME_REMBOURSEMENT" },
      "interventions": [ { "typeAlerte": "DESATURATION", "statutAdministratif": "NON_COUVERT", "statutPriseEnCharge": "AMBULANCE_ENVOYEE" } ] } },
  "errors": [ { "message": "Service gRPC télémétrie indisponible : Status{code=UNAVAILABLE...}",
      "path": ["patientDashboard", "dernieresConstantes"],
      "extensions": { "classification": "INTERNAL_ERROR", "code": "SERVICE_INDISPONIBLE", "service": "gRPC télémétrie" } } ] }
```
Codes d'erreur : `PATIENT_INTROUVABLE` (NOT_FOUND), `SERVICE_INDISPONIBLE` (INTERNAL_ERROR), `REQUETE_INVALIDE` (BAD_REQUEST),
plus les erreurs de validation du schéma (type ou argument inconnu) produites automatiquement par GraphQL.

## 4. gRPC — `TelemetryService`

| RPC | Type | Utilisé par | Justification |
|---|---|---|---|
| `StreamVitals(stream VitalSignReading) returns (stream TelemetryAck)` | **bidirectionnel** | capteur IoT | flux continu de mesures + accusé immédiat par mesure, sans fermer le flux |
| `SubscribeAlerts(AlertSubscription) returns (stream MedicalAlert)` | **streaming serveur** | orchestrateur | les alertes sont **poussées** dès leur détection (pas de polling) |
| `GetLatestVitals(PatientRequest) returns (VitalSignReading)` | unary | GraphQL | lecture ponctuelle |
| `GetRecentAlerts(PatientRequest) returns (AlertList)` | unary | GraphQL | lecture ponctuelle |

Statuts : `INVALID_ARGUMENT` (identifiant mal formé), `NOT_FOUND` (aucune mesure), `UNAVAILABLE` / `DEADLINE_EXCEEDED` côté client.
Dans le flux bidirectionnel, une mesure invalide n'interrompt **pas** le flux : elle reçoit `valide=false` + `erreurs[]`.

Exemple d'échange (texte JSON équivalent au binaire Protobuf) :
```json
→ { "patient_id": "P001", "capteur_id": "CARDIO-P001", "frequence_cardiaque": 148, "saturation_oxygene": 86,
    "temperature": 38.4, "tension_systolique": 90, "frequence_respiratoire": 27 }
← { "patient_id": "P001", "valide": true, "alerte_generee": true,
    "alerte": { "alerte_id": "ALT-3F9A21C4", "types": ["TACHYCARDIE","DESATURATION","DETRESSE_RESPIRATOIRE"],
                "priorite": "CRITIQUE", "score_risque": 14 } }
→ { "patient_id": "PATIENT-X", "frequence_cardiaque": 400 }
← { "patient_id": "PATIENT-X", "valide": false,
    "erreurs": ["patient_id invalide (format attendu P001) : 'PATIENT-X'", "capteur_id manquant", "frequence_cardiaque hors plage [20-250] : 400", "..."] }
```
Test manuel avec grpcurl (le serveur n'active pas la réflexion, on fournit le .proto) :
```bash
grpcurl -plaintext -import-path telemetry-grpc-service/src/main/proto -proto telemetry.proto \
  -d '{"patient_id":"P001"}' localhost:9090 healthcare.telemetry.TelemetryService/GetLatestVitals
```
Postman (onglet gRPC) : importer `telemetry.proto`, URL `localhost:9090`.
